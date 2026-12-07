export function csvCell(value) {
  let text = String(value ?? '')
  if (typeof value === 'string' && /^[\u0000-\u0020\uFEFF]*[=+@-]|^[\t\r\n]/.test(text)) {
    text = "'" + text
  }
  return `"${text.replace(/"/g, '""')}"`
}
