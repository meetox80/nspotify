(() => {
  const port = browser.runtime.connect({ name: "form" });
  const ids = new Map();
  let next = 0;
  let last = "";

  const idOf = (element) => {
    if (!element.dataset.nsId) element.dataset.nsId = String(++next);
    ids.set(element.dataset.nsId, element);
    return element.dataset.nsId;
  };

  const visible = (element) => {
    const box = element.getBoundingClientRect();
    const style = getComputedStyle(element);
    return box.width > 1 && box.height > 1 && style.visibility !== "hidden" && style.display !== "none";
  };

  const outside = (element) => !element.closest("#onetrust-consent-sdk, footer, header, .grecaptcha-badge");

  const text = (element) => (element ? element.innerText.trim().replace(/\s+/g, " ") : "");

  const labelOf = (input) =>
    text(input.labels && input.labels[0]) || input.getAttribute("aria-label") || input.placeholder || input.name || "";

  const isDigit = (input) => input.maxLength === 1 || /^digit \d+ of \d+$/i.test(input.getAttribute("aria-label") || "");

  const describe = () => {
    ids.clear();
    const inputs = [...document.querySelectorAll("input")].filter(
      (input) => ["text", "email", "password", "tel", "number", "checkbox"].includes(input.type) && outside(input) &&
        (visible(input) || (input.type === "checkbox" && input.labels[0] && visible(input.labels[0]))),
    );
    const digits = inputs.filter(isDigit);
    const fields = inputs
      .filter((input) => !isDigit(input) || input === digits[0])
      .map((input) => ({
        id: idOf(input),
        type: isDigit(input) ? "code" : input.type,
        label: isDigit(input) ? "Code" : labelOf(input),
        length: isDigit(input) ? digits.length : 0,
        checked: input.checked,
      }));
    const buttons = [...document.querySelectorAll("button, a[href], [role=button]")]
      .filter((element) => outside(element) && visible(element) && text(element) && !element.disabled)
      .filter((element) => !element.closest("label"))
      .map((element) => ({
        id: idOf(element),
        label: text(element),
        primary: element.type === "submit" || element.dataset.testid === "login-button",
        minor: /polic|privacy|terms|legal/i.test(element.getAttribute("href") || ""),
      }));
    const errors = [...document.querySelectorAll("[role=alert], [aria-live=assertive], [data-encore-id=banner], [id$=error]")]
      .filter(visible)
      .map(text)
      .filter(Boolean);
    const title = text(document.querySelector("h1"));
    const paragraphs = [...document.querySelectorAll("main p, section p, h2")]
      .filter((element) => outside(element) && visible(element))
      .map(text)
      .filter((value) => value && !errors.includes(value) && !/have an account\?$/i.test(value))
      .slice(0, 3);
    const captcha = [...document.querySelectorAll("iframe[src*='recaptcha'][src*='bframe'], iframe[src*='hcaptcha'], iframe[src*='arkoselabs']")]
      .some((frame) => visible(frame) && frame.getBoundingClientRect().height > 200 && frame.getBoundingClientRect().top >= 0);
    return { title, text: paragraphs, errors: [...new Set(errors)], fields, buttons, captcha };
  };

  const publish = () => {
    const state = describe();
    const encoded = JSON.stringify(state);
    if (encoded === last) return;
    last = encoded;
    port.postMessage(state);
  };

  const fill = (element, value) => {
    element.focus();
    element.value = value;
    element.dispatchEvent(new Event("input", { bubbles: true }));
    element.dispatchEvent(new Event("change", { bubbles: true }));
  };

  port.onMessage.addListener(({ values, click }) => {
    for (const [id, value] of Object.entries(values || {})) {
      const element = ids.get(id);
      if (!element) continue;
      if (element.type === "checkbox") {
        if (element.checked !== value) element.click();
      } else if (isDigit(element)) {
        const boxes = [...document.querySelectorAll("input")].filter(isDigit);
        [...value].slice(0, boxes.length).forEach((digit, index) => fill(boxes[index], digit));
      } else {
        fill(element, value);
      }
    }
    const target = ids.get(click);
    if (target) setTimeout(() => target.click(), 150);
    last = "";
    setTimeout(publish, 600);
  });

  let scheduled = false;
  new MutationObserver(() => {
    if (scheduled) return;
    scheduled = true;
    setTimeout(() => {
      scheduled = false;
      publish();
    }, 300);
  }).observe(document.documentElement, { subtree: true, childList: true, attributes: true, characterData: true });
  publish();
})();
