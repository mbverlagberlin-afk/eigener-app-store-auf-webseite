'use strict';
const oeffne = async () => {
  const url = chrome.runtime.getURL('index.html');
  const [da] = await chrome.runtime.getContexts({ contextTypes: ['TAB'], documentUrls: [url] });
  if (da) { await chrome.tabs.update(da.tabId, { active: true }); await chrome.windows.update(da.windowId, { focused: true }); } else await chrome.tabs.create({ url });
};
chrome.action.onClicked.addListener(oeffne);
chrome.runtime.onInstalled.addListener(d => { if (d.reason === 'install') oeffne(); });
chrome.alarms.onAlarm.addListener(async a => {
  if (a.name !== 'sicherung') return;
  const { gesichert } = await chrome.storage.local.get('gesichert');
  if (gesichert && Date.now() - gesichert < 6.5 * 864e5) return;
  chrome.notifications.create('sicherung', { type: 'basic', iconUrl: 'symbol-128.png', title: 'Zeit für eine Sicherung', message: gesichert ? 'Deine letzte Sicherung ist ' + Math.floor((Date.now() - gesichert) / 864e5) + ' Tage her.' : 'Du hast noch nichts gesichert.' });
});
chrome.notifications.onClicked.addListener(id => { chrome.notifications.clear(id); oeffne(); });
