package com.jooyeon.market.ingester;

import java.net.http.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import com.fasterxml.jackson.databind.*;

public class KisAuth {
  private static final ObjectMapper M = new ObjectMapper();

  public static String issueApprovalKey(String baseUrl, String appKey, String appSecret) {
    try {
      var uri = URI.create(baseUrl + "/oauth2/Approval");
      var body = M.createObjectNode()
          .put("appkey", appKey)
          .put("secretkey", appSecret)
          .toString();
      var req = HttpRequest.newBuilder(uri)
          .header("Content-Type","application/json")
          .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
          .build();
      var res = HttpClient.newHttpClient().send(req, HttpResponse.BodyHandlers.ofString());
      var json = M.readTree(res.body());
      return json.get("approval_key").asText();
    } catch (Exception e) {
      throw new RuntimeException("KIS approval_key 발급 실패", e);
    }
  }
}

