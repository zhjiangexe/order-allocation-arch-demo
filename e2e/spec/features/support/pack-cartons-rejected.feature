@ignore
Feature: 送出一次會被擋下的建箱
  Scenario:
    Given url outboundUrl
    And path 'shipments', shipmentId, 'packing', 'cartons'
    And request body
    When method post
    Then match responseStatus == status
    * def codeMatches = code == null || response.code == code
    And match codeMatches == true
