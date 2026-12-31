@ignore
Feature: 送出一次會被擋下的揀貨確認
  Scenario:
    Given url outboundUrl
    And path 'pick-tasks', pickTaskId, 'confirm'
    And request body
    When method post
    Then match responseStatus == status
    * def codeMatches = code == null || response.code == code
    And match codeMatches == true
