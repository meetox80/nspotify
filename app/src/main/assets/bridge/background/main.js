import { createBridge } from "./bridge.js";

createBridge(browser.runtime.connectNative("bridge")).start();
