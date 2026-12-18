/**
 * 轻量导出表格为 UTF-8 BOM CSV（Windows Excel 双击直接打开无中文乱码）。
 */
export function exportToExcelCsv(filename, headers, rows) {
  const escapeCell = (val) => {
    let s = val == null ? '' : String(val)
    // 防止表格软件把以 = + - @ 开头的单元格内容当成公式执行
    if (/^[=+\-@\t\r]/.test(s)) {
      s = "'" + s
    }
    if (/[",\r\n]/.test(s)) {
      return '"' + s.replace(/"/g, '""') + '"'
    }
    return s
  }
  const lines = [
    headers.map(escapeCell).join(','),
    ...rows.map((row) => row.map(escapeCell).join(',')),
  ]
  const blob = new Blob(['\uFEFF' + lines.join('\r\n')], { type: 'text/csv;charset=utf-8;' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename.endsWith('.csv') ? filename : `${filename}.csv`
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  URL.revokeObjectURL(url)
}
