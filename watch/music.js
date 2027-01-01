// Music: controls the phone's and laptop's players through the bridge app.
// A: play/pause. Hold A (1 s): switch player. L: next. Hold L (1.5 s): previous.
// LAP is lit while the laptop's player is the one being controlled.
// Messages are listed in README.md.
// Case and padding matter: digits 1 and 3 can't draw every letter (no P or L).
var REPLY_MS = 4000;
var SCROLL_MS = 300;
var waitId = -1;
var scrollId = -1;
var armed = -1;          // button whose release still counts as a tap
var title = '';
var off = 0;
var word = '------';
const subscribe = E_BUTTONS + E_A_LONG + E_L_LONG + E_BLE_RX + E_BLE_CONNECT + E_BLE_DISCONNECT;

function stopWait() {
  if (waitId !== -1) Ollee.clearTimeout(waitId);
  waitId = -1;
}

function stopScroll() {
  if (scrollId !== -1) Ollee.clearInterval(scrollId);
  scrollId = -1;
}

function show(text) {
  stopScroll();
  word = text;
  Ollee.drawMain(text);
}

function noReply() {
  waitId = -1;
  show('no APP');
}

// Sends msg and expects any answer from the bridge within REPLY_MS
function ask(msg) {
  stopWait();
  if (!Ollee.connected() || !Ollee.send(msg)) {
    show('no bt ');
    return;
  }
  waitId = Ollee.setTimeout(noReply, REPLY_MS);
}

// One pass of the title, then back to the play state
function scrollStep() {
  off++;
  if (off > title.length) {
    show(word);
    return;
  }
  Ollee.drawMain((title + '      ').slice(off, off + 6));
}

function startScroll() {
  stopScroll();
  off = 0;
  Ollee.drawMain((title + '      ').slice(0, 6));
  scrollId = Ollee.setInterval(scrollStep, SCROLL_MS);
}

function enter() {
  armed = -1;
  Ollee.clear();
  show('------');
  ask('?');
}

function exit() {
  stopWait();
  stopScroll();
  if (Ollee.connected()) Ollee.send('X');
}

function press(msg) {
  Ollee.beepShort();
  ask(msg);
}

// Taps act on release, so that a hold doesn't also count as a tap
function button(btn, event, millis) {
  if (event === E_DOWN) {
    armed = btn;
  } else if (armed === btn) {
    armed = -1;
    press(btn === B_A ? 'P' : 'N');
  }
}

function a_long() {
  armed = -1;
  press('W');
}

function l_long() {
  armed = -1;
  press('B');
}

function ble_rx(data) {
  var kind = data.charAt(0);
  if (data === 'H') ask('?');
  else if (data === 'K') stopWait();
  else if (kind === 'S') {
    stopWait();
    var s = data.charAt(1);
    Ollee.drawLap(data.charAt(2) === 'L');
    show(s === '1' ? ' PlAY ' : s === '0' ? ' PAUSE' : 'nonE  ');
  } else if (kind === 'T') {
    title = data.slice(1);
    startScroll();
  } else if (kind === 'U') title += data.slice(1);
}

// The bridge isn't listening yet at this point: it sends 'H' when it is
function ble_connect() {
  show('------');
}

function ble_disconnect() {
  stopWait();
  show('no bt ');
}
