// Ershein mail sender — a Google Apps Script web app that sends e-mail from YOUR Gmail.
// 1) script.google.com → New project → paste this file.
// 2) Project Settings → Script properties → add SECRET = (a long random password you invent).
// 3) Deploy → New deployment → Web app → Execute as: Me, Who has access: Anyone → Deploy → copy the URL.
// 4) In Railway: MAIL_SCRIPT_URL = that URL, MAIL_SCRIPT_SECRET = the same SECRET.
// Gmail allows about 100 e-mails a day this way: plenty for the demo.
function doPost(e) {
  var body = JSON.parse(e.postData.contents);
  var secret = PropertiesService.getScriptProperties().getProperty('SECRET');
  if (!secret || body.secret !== secret) {
    return ContentService.createTextOutput('denied');
  }
  if (!/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(body.to || '')) {
    return ContentService.createTextOutput('bad address');
  }
  MailApp.sendEmail({ to: body.to, subject: String(body.subject).slice(0, 120), htmlBody: body.html, body: body.text, name: 'Ershein قرشين' });
  return ContentService.createTextOutput('ok');
}
