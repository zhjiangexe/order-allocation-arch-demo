function fn(shipmentLines) {
  // 訂單可以有兩行同一個 SKU；裝箱時同一個 SKU 只填一次總數。
  var lines = [];
  for (var i = 0; i < shipmentLines.length; i++) {
    var line = shipmentLines[i];
    var same = lines.filter(x => x.skuCode == line.skuCode);
    if (same.length > 0) {
      same[0].quantity = same[0].quantity + line.quantity;
    } else {
      lines.push({ skuCode: line.skuCode, quantity: line.quantity });
    }
  }
  return lines;
}
