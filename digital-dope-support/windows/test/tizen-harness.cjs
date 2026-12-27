const { app, BrowserWindow } = require('electron');
const path = require('node:path');
app.whenReady().then(() => {
  const win = new BrowserWindow({ width: 1920, height: 1080, webPreferences: { sandbox: true, nodeIntegration: false, contextIsolation: true, partition: 'tizen-ui-test' } });
  win.setMenu(null);
  win.loadFile(path.resolve(__dirname, '../../tizen/index.html'));
});
app.on('window-all-closed', () => app.quit());
