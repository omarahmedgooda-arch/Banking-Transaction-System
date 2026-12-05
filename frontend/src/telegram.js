// Opens the bot with a one-time link code. The tab is opened right on the tap (before the server answers),
// because Safari and some phones block a window opened after an await. In the Android app (or if the
// browser blocks new tabs) the page itself goes to Telegram instead.
import { post } from './api';
import { isNative } from './native';

export async function openTelegram() {
  const tab = isNative() ? null : window.open('', '_blank');
  try {
    const { url } = await post('/api/me/telegram/link');
    if (tab && !tab.closed) tab.location.href = url;
    else window.location.href = url;
  } catch (e) {
    if (tab) tab.close();
    throw e;
  }
}
