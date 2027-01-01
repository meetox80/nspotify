(() => {
  const PORT_NAME = "form";
  const PUBLISH_DEBOUNCE = 300;
  const SUBMIT_DELAY = 150;
  const REPUBLISH_DELAY = 600;
  const FIELD_TYPES = new Set(["text", "email", "password", "tel", "number", "checkbox"]);
  const IGNORED_REGIONS = "#onetrust-consent-sdk, footer, header, .grecaptcha-badge";
  const ERROR_SELECTOR = "[role=alert], [aria-live=assertive], [data-encore-id=banner], [id$=error]";
  const CAPTCHA_SELECTOR = "iframe[src*='recaptcha'][src*='bframe'], iframe[src*='hcaptcha'], iframe[src*='arkoselabs']";
  const MIN_CAPTCHA_HEIGHT = 200;
  const MAX_PARAGRAPHS = 3;

  const port = browser.runtime.connect({ name: PORT_NAME });
  const registry = new Map();
  let counter = 0;
  let lastPublished = "";

  const idOf = (element) => {
    element.dataset.nsId ||= String(++counter);
    registry.set(element.dataset.nsId, element);
    return element.dataset.nsId;
  };

  const isVisible = (element) => {
    const box = element.getBoundingClientRect();
    const style = getComputedStyle(element);
    return box.width > 1 && box.height > 1 && style.visibility !== "hidden" && style.display !== "none";
  };

  const isRelevant = (element) => !element.closest(IGNORED_REGIONS);

  const textOf = (element) => (element ? element.innerText.trim().replace(/\s+/g, " ") : "");

  const labelOf = (input) =>
    textOf(input.labels?.[0]) || input.getAttribute("aria-label") || input.placeholder || input.name || "";

  const isDigitBox = (input) =>
    input.maxLength === 1 || /^digit \d+ of \d+$/i.test(input.getAttribute("aria-label") || "");

  const isShownInput = (input) =>
    FIELD_TYPES.has(input.type) &&
    isRelevant(input) &&
    (isVisible(input) || (input.type === "checkbox" && input.labels[0] && isVisible(input.labels[0])));

  const describeFields = () => {
    const inputs = [...document.querySelectorAll("input")].filter(isShownInput);
    const digits = inputs.filter(isDigitBox);
    return inputs
      .filter((input) => !isDigitBox(input) || input === digits[0])
      .map((input) => ({
        id: idOf(input),
        type: isDigitBox(input) ? "code" : input.type,
        label: isDigitBox(input) ? "Code" : labelOf(input),
        length: isDigitBox(input) ? digits.length : 0,
        checked: input.checked,
      }));
  };

  const describeButtons = () =>
    [...document.querySelectorAll("button, a[href], [role=button]")]
      .filter((element) => isRelevant(element) && isVisible(element) && textOf(element) && !element.disabled)
      .filter((element) => !element.closest("label"))
      .map((element) => ({
        id: idOf(element),
        label: textOf(element),
        primary: element.type === "submit" || element.dataset.testid === "login-button",
        minor: /polic|privacy|terms|legal/i.test(element.getAttribute("href") || ""),
      }));

  const collectErrors = () => [
    ...new Set([...document.querySelectorAll(ERROR_SELECTOR)].filter(isVisible).map(textOf).filter(Boolean)),
  ];

  const collectParagraphs = (errors) =>
    [...document.querySelectorAll("main p, section p, h2")]
      .filter((element) => isRelevant(element) && isVisible(element))
      .map(textOf)
      .filter((value) => value && !errors.includes(value) && !/have an account\?$/i.test(value))
      .slice(0, MAX_PARAGRAPHS);

  const hasCaptcha = () =>
    [...document.querySelectorAll(CAPTCHA_SELECTOR)].some((frame) => {
      const box = frame.getBoundingClientRect();
      return isVisible(frame) && box.height > MIN_CAPTCHA_HEIGHT && box.top >= 0;
    });

  const describe = () => {
    registry.clear();
    const errors = collectErrors();
    return {
      title: textOf(document.querySelector("h1")),
      text: collectParagraphs(errors),
      errors,
      fields: describeFields(),
      buttons: describeButtons(),
      captcha: hasCaptcha(),
    };
  };

  const publish = () => {
    const state = describe();
    const encoded = JSON.stringify(state);
    if (encoded === lastPublished) return;
    lastPublished = encoded;
    port.postMessage(state);
  };

  const fill = (element, value) => {
    element.focus();
    element.value = value;
    element.dispatchEvent(new Event("input", { bubbles: true }));
    element.dispatchEvent(new Event("change", { bubbles: true }));
  };

  const fillDigits = (value) => {
    const boxes = [...document.querySelectorAll("input")].filter(isDigitBox);
    [...value].slice(0, boxes.length).forEach((digit, index) => fill(boxes[index], digit));
  };

  const apply = (element, value) => {
    if (element.type === "checkbox") {
      if (element.checked !== value) element.click();
    } else if (isDigitBox(element)) {
      fillDigits(value);
    } else {
      fill(element, value);
    }
  };

  port.onMessage.addListener(({ values, click }) => {
    for (const [id, value] of Object.entries(values || {})) {
      const element = registry.get(id);
      if (element) apply(element, value);
    }
    const target = registry.get(click);
    if (target) setTimeout(() => target.click(), SUBMIT_DELAY);
    lastPublished = "";
    setTimeout(publish, REPUBLISH_DELAY);
  });

  let publishPending = false;
  new MutationObserver(() => {
    if (publishPending) return;
    publishPending = true;
    setTimeout(() => {
      publishPending = false;
      publish();
    }, PUBLISH_DEBOUNCE);
  }).observe(document.documentElement, { subtree: true, childList: true, attributes: true, characterData: true });

  publish();
})();
