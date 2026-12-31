@ignore
Feature: 掃一箱上車並確認上車了

  Scenario:
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads', loadId, 'loaded-cartons'
    And request { cartonNo: '#(cartonNo)' }
    When method post
    Then status 200
    And match response contains { cartonNo: '#(cartonNo)', loaded: true, problems: [] }
