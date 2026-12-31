function fn(input) {
  // 沒有特別指定時，交給測試資料裡啟用中的物流商（fixtures/e2e-catalog.sql），
  // 讓每一條履約流程都順便驗證出貨單帶著訂單指定的物流商。
  var deliveryMethod = input.deliveryMethod || 'CARRIER';
  var carrierId = input.carrierId || (deliveryMethod == 'CARRIER' ? karate.get('carrierId') : null);
  var order = {
    ownerId: input.ownerId,
    externalOrderNo: input.externalOrderNo,
    shipToZone: '100',
    shipToAddress: '台北市中正區 Karate 測試路 1 號',
    promisedDeliveryDate: '2099-01-02',
    dispatchBy: '2099-01-01T12:00:00Z',
    releasePriority: 50,
    facilityId: input.facilityId,
    deliveryMethod: deliveryMethod,
    lines: input.lines
  };
  if (carrierId) {
    order.carrierId = carrierId;
  }
  return order;
}
