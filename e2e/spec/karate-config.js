function fn() {
  var System = Java.type('java.lang.System');
  var UUID = Java.type('java.util.UUID');
  var baseUrl = System.getenv('E2E_BASE_URL') || 'http://localhost:28290';
  var connectUrl = System.getenv('E2E_CONNECT_URL') || 'http://localhost:28293';
  var connectorName = System.getenv('E2E_CONNECTOR_NAME') || 'archone-karate-e2e-outbox';
  var ownerId = '00000000-0000-0000-0000-000000000001';
  var facilityId = '00000000-0000-0000-0000-000000000011';
  var locationId = '00000000-0000-0000-0000-000000000021';
  var carrierId = '00000000-0000-0000-0000-000000000051';

  karate.configure('connectTimeout', 5000);
  karate.configure('readTimeout', 10000);
  // 只有 monolith 需要登入；run.sh 登入後傳入通行證。
  var accessToken = System.getenv('E2E_ACCESS_TOKEN');
  if (accessToken) {
    karate.configure('headers', { Authorization: 'Bearer ' + accessToken });
  }

  return {
    baseUrl: baseUrl,
    orderingUrl: System.getenv('E2E_ORDERING_URL') || baseUrl,
    inventoryUrl: System.getenv('E2E_INVENTORY_URL') || baseUrl,
    fulfillmentUrl: System.getenv('E2E_FULFILLMENT_URL') || baseUrl,
    inboundUrl: System.getenv('E2E_INBOUND_URL') || baseUrl,
    outboundUrl: System.getenv('E2E_OUTBOUND_URL') || baseUrl,
    logisticsDataUrl: System.getenv('E2E_LOGISTICS_DATA_URL') || baseUrl,
    orchestrationMode: System.getenv('E2E_ORCHESTRATION_MODE') || 'events',
    // 沒有登入的部署，操作紀錄上沒有操作的人。
    signedIn: !!accessToken,
    anotherAccessToken: System.getenv('E2E_ANOTHER_ACCESS_TOKEN') || null,
    connectUrl: connectUrl,
    connectorName: connectorName,
    ownerId: ownerId,
    facilityId: facilityId,
    locationId: locationId,
    secondLocationId: '00000000-0000-0000-0000-000000000027',
    thirdLocationId: '00000000-0000-0000-0000-000000000028',
    carrierId: carrierId,
    disabledCarrierId: '00000000-0000-0000-0000-000000000053',
    isolationOwnerId: '00000000-0000-0000-0000-000000000002',
    isolationFacilityId: '00000000-0000-0000-0000-000000000012',
    isolationLocationId: '00000000-0000-0000-0000-000000000022',
    newId: function() {
      return UUID.randomUUID().toString();
    },
    now: function() {
      return new Date().toISOString();
    }
  };
}
