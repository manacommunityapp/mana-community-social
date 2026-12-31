Feature: Social microservice chat, groups, and engagement API verification

  Background:
    * url baseUrl

  Scenario: Unauthenticated social calls fail and authenticated resident lists groups, conversations, and score
    * configure headers = null
    Given path '/api/groups'
    When method GET
    Then match [401, 403] contains responseStatus

    Given path '/api/groups'
    And header Authorization = 'Bearer ' + residentToken
    When method GET
    Then match [200, 403] contains responseStatus

    Given path '/api/chat/conversations'
    And header Authorization = 'Bearer ' + residentToken
    When method GET
    Then status 200

    Given path '/api/engagement/score'
    And header Authorization = 'Bearer ' + residentToken
    When method GET
    Then status 200
