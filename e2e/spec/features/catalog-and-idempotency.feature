# 業務規格：e2e/biz-bdd/features/catalog-and-idempotency.feature
@events @business-flow
Feature: 下單前主檔與同步命令的邊界行為

  Background:
    * configure retry = { count: 30, interval: 500 }
    * def buildOrderRequest = read('support/build-order-request.js')
    * def buildStockReceiptRequest = read('support/build-stock-receipt-request.js')

  # case-id: CAT-001
  Scenario: 下單端可以依貨主逐層取得商品、規格、可用倉與庫位
    # 這些查詢是實際下單流程的前置步驟，不直接假設 UI 已知道所有 UUID。
    Given url logisticsDataUrl
    And path 'owners'
    When method get
    Then status 200
    And match response contains deep { ownerId: '#(ownerId)', code: 'OWNER-A', name: '甲貨主' }

    # 商品與 SKU 都受 owner 邊界限制，避免拿到其他貨主的規格。
    Given url logisticsDataUrl
    And path 'owners', ownerId, 'products'
    When method get
    Then status 200
    And match response contains deep { ownerId: '#(ownerId)', productCode: 'P-TEA', temperatureZone: 'AMBIENT' }

    Given url logisticsDataUrl
    And path 'owners', ownerId, 'products', 'P-TEA', 'skus'
    When method get
    Then status 200
    And match response contains deep { ownerId: '#(ownerId)', skuCode: 'E2E-EVT-HAPPY', productCode: 'P-TEA' }

    # 可用倉與庫位決定訂單能選擇的實際履約位置。
    Given url logisticsDataUrl
    And path 'owners', ownerId, 'facilities'
    When method get
    Then status 200
    And match response contains deep { facilityId: '#(facilityId)', code: 'WH-NORTH', name: '北部倉' }

    Given url inventoryUrl
    And path 'facilities', facilityId, 'locations'
    When method get
    Then status 200
    And match response contains deep { locationId: '#(locationId)', code: 'WH-NORTH/Stock' }

  # case-id: CAT-002
  Scenario: 相同貨主與上游單號不能建立第二張實體訂單
    # 目前訂單 API 對重送明確回 409；這能防止同一張單出貨兩次，但尚不是「回傳原訂單」式冪等。
    * def externalOrderNo = 'KARATE-DUPLICATE-' + newId()
    * def order = buildOrderRequest({ ownerId: ownerId, facilityId: facilityId, externalOrderNo: externalOrderNo, lines: [{ skuCode: 'E2E-ORDER-DUPLICATE', quantity: 1 }] })
    Given url orderingUrl
    And path 'orders'
    And request order
    When method post
    Then status 200
    And match response.orderId == '#uuid'

    # 完全相同的命令重送，也不能建立第二張訂單。
    Given url orderingUrl
    And path 'orders'
    And request order
    When method post
    Then status 409
    And match response.code == 'DATA_CONFLICT'

  # case-id: CAT-003
  Scenario: 收貨以 receiptId 保證重試不會重複入帳，內容不同則拒絕
    # 第一次與完全相同的 retry 都成功；第二次不能讓庫存從 5 變成 10。
    * def sku = 'E2E-RECEIPT-IDEMPOTENCY'
    * def receiptId = newId()
    * def receipt = buildStockReceiptRequest({ receiptId: receiptId, ownerId: ownerId, facilityId: facilityId, locationId: locationId, sku: sku, quantity: 5 })
    Given url inventoryUrl
    And path 'stock-receipts'
    And request receipt
    When method post
    Then status 200
    And match response == { receiptId: '#(receiptId)', sku: '#(sku)', quantity: 5 }

    # 模擬上游未收到 response 後，以相同 receiptId 重送相同內容。
    Given url inventoryUrl
    And path 'stock-receipts'
    And request receipt
    When method post
    Then status 200

    # 從庫存 read model 確認 retry 沒有造成重複入帳。
    Given url inventoryUrl
    And path 'stock-quants'
    And param ownerId = ownerId
    And param locationId = locationId
    When method get
    Then status 200
    * def skuStock = karate.filter(response.skus, function(x){ return x.sku == sku })[0]
    * def receiptBatch = karate.filter(skuStock.batches, function(x){ return x.inDate == '2026-08-24' })[0]
    And match receiptBatch.onHandQuantity == 5
    And match receiptBatch.reservedQuantity == 0

    # 同一個冪等鍵不能代表另一份業務內容，否則 retry 會變成改單。
    * def conflictingReceipt = buildStockReceiptRequest({ receiptId: receiptId, ownerId: ownerId, facilityId: facilityId, locationId: locationId, sku: sku, quantity: 6 })
    Given url inventoryUrl
    And path 'stock-receipts'
    And request conflictingReceipt
    When method post
    Then status 409
    And match response.code == 'INVENTORY_STOCK_RECEIPT_REQUEST_CONFLICT'

  # case-id: CAT-004
  Scenario: 下單一定要說怎麼送；交給物流商時那一家必須存在而且沒有停用
    # 下單畫面列出的就是這份清單裡沒有停用的那幾家。
    Given url logisticsDataUrl
    And path 'carriers'
    When method get
    Then status 200
    And match response contains deep { carrierId: '#(carrierId)', code: 'SWIFT', disabled: false }
    And match response contains deep { carrierId: '#(disabledCarrierId)', code: 'OLDLINE', disabled: true }

    * def lines = [{ skuCode: 'E2E-ORDER-DUPLICATE', quantity: 1 }]
    * def rejected = function(change){ var order = buildOrderRequest({ ownerId: ownerId, facilityId: facilityId, externalOrderNo: 'KARATE-DELIVERY-' + newId(), lines: lines }); change(order); return order }

    # 沒有說怎麼送。
    Given url orderingUrl
    And path 'orders'
    And request rejected(function(order){ delete order.deliveryMethod; delete order.carrierId })
    When method post
    Then status 400

    # 交給物流商，卻沒有說哪一家。
    Given url orderingUrl
    And path 'orders'
    And request rejected(function(order){ delete order.carrierId })
    When method post
    Then status 400

    # 自己的車不經過物流商，帶了反而是矛盾的指示。
    Given url orderingUrl
    And path 'orders'
    And request rejected(function(order){ order.deliveryMethod = 'OWN_FLEET' })
    When method post
    Then status 400

    # 已停用的物流商不再接新訂單。
    Given url orderingUrl
    And path 'orders'
    And request rejected(function(order){ order.carrierId = disabledCarrierId })
    When method post
    Then status 422
    And match response.code == 'ORDER_CARRIER_NOT_AVAILABLE'

    # 不存在的物流商得到同一個說得出原因的錯誤。
    Given url orderingUrl
    And path 'orders'
    And request rejected(function(order){ order.carrierId = newId() })
    When method post
    Then status 422
    And match response.code == 'ORDER_CARRIER_NOT_AVAILABLE'

    # 貨主自取不需要物流商。
    * def pickup = buildOrderRequest({ ownerId: ownerId, facilityId: facilityId, externalOrderNo: 'KARATE-PICKUP-' + newId(), deliveryMethod: 'OWNER_PICKUP', lines: lines })
    Given url orderingUrl
    And path 'orders'
    And request pickup
    When method post
    Then status 200
    And match response contains { deliveryMethod: 'OWNER_PICKUP', carrierId: '#null' }
