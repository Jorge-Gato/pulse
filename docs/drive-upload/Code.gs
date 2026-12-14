/**
 * PULSE daily CSV upload. Runs as the Google account that deploys it
 * and writes into that account's Drive.
 *
 * Deploy
 * 1. Open https://script.google.com while signed in as the account that should own the files
 *    (the same account that fills the "Email Docs" folder).
 * 2. New project. Replace the default file with this script. Save.
 * 3. Project Settings → Script properties → add PULSE_TOKEN. Value: a long random string.
 *    Do not put that string in the app repo or in git.
 * 4. Deploy → New deployment → gear → Web app.
 *    Execute as: Me
 *    Who has access: Anyone
 *    Deploy, authorize, and copy the Web app URL (it ends in /exec).
 * 5. On the phone: Settings → Google Drive. Paste the URL, set the folder (PULSE),
 *    paste the token, leave Upload on, tap Test connection.
 * 6. After you change this script or the token: Deploy → Manage deployments →
 *    Edit → Version: New version → Deploy. Update the token on the phone if it changed.
 *
 * "Anyone" means the URL is not a Google login. The token is what rejects other callers.
 * The script runs as you, so the folder is created in your Drive.
 *
 * POST JSON: { "token", "folder", "name", "csv", "probe" }
 * probe:true checks the token and does not write a file.
 * A file with the same name in the folder is updated. Extras with that name are trashed.
 */
var MAX_CHARS = 9000000;

function doPost(e) {
  try {
    var body = JSON.parse((e && e.postData && e.postData.contents) || "{}");
    if (!tokenOk_(body.token)) return json_({ ok: false, error: "unauthorized" });
    if (body.probe === true) return json_({ ok: true, probe: true });
    var folderName = String(body.folder || "PULSE").trim();
    var name = String(body.name || "").trim();
    var csv = String(body.csv == null ? "" : body.csv);
    if (!folderOk_(folderName)) return json_({ ok: false, error: "bad folder" });
    if (!nameOk_(name)) return json_({ ok: false, error: "bad name" });
    if (csv.length > MAX_CHARS) return json_({ ok: false, error: "too large" });
    var lock = LockService.getScriptLock();
    lock.waitLock(30000);
    try {
      var folder = folderByName_(folderName);
      var matches = folder.getFilesByName(name);
      var file;
      var updated = false;
      if (matches.hasNext()) {
        file = matches.next();
        file.setContent(csv);
        updated = true;
        while (matches.hasNext()) matches.next().setTrashed(true);
      } else {
        file = folder.createFile(name, csv, MimeType.CSV);
      }
      return json_({ ok: true, id: file.getId(), updated: updated });
    } finally {
      lock.releaseLock();
    }
  } catch (err) {
    return json_({ ok: false, error: "failed" });
  }
}

function doGet() {
  return json_({ ok: true, service: "pulse-drive" });
}

function tokenOk_(got) {
  var want = PropertiesService.getScriptProperties().getProperty("PULSE_TOKEN") || "";
  var a = String(got || "");
  var b = String(want);
  if (!b || a.length !== b.length) return false;
  var diff = 0;
  for (var i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

function folderOk_(name) {
  if (!name || name.length > 80) return false;
  if (name.indexOf("/") >= 0 || name.indexOf("\\") >= 0 || name.indexOf(":") >= 0) return false;
  return name !== "." && name !== "..";
}

function nameOk_(name) {
  return /^pulse-\d{4}-\d{2}-\d{2}\.csv$/.test(name);
}

function folderByName_(name) {
  var props = PropertiesService.getScriptProperties();
  var savedId = props.getProperty("PULSE_FOLDER_ID");
  if (savedId) {
    try {
      var saved = DriveApp.getFolderById(savedId);
      if (!saved.isTrashed() && saved.getName() === name) return saved;
    } catch (err) {}
  }
  var found = DriveApp.getFoldersByName(name);
  var folder = found.hasNext() ? found.next() : DriveApp.createFolder(name);
  props.setProperty("PULSE_FOLDER_ID", folder.getId());
  return folder;
}

function json_(obj) {
  return ContentService
    .createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}
