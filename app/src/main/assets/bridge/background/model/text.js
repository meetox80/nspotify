export const plainText = (html) => new DOMParser().parseFromString(html, "text/html").body.textContent.trim();
