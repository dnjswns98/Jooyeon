package com.example.pushgw;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import java.util.Map;
import java.util.HashMap;

public final class Jsons {
  private static final ObjectMapper M = new ObjectMapper()
      .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

  private Jsons(){}

  public static String stringify(Object v) {
    try {
      return M.writeValueAsString(v);
    } catch (JsonProcessingException e) {
      System.err.println("[Jsons] Failed to stringify object: " + e.getMessage());
      // 기본 에러 메시지 반환
      return "{\"error\":\"JSON serialization failed\"}";
    }
  }

  @SuppressWarnings("unchecked")
  public static Map<String,Object> parseMap(String s) {
    if (s == null || s.trim().isEmpty()) {
      System.err.println("[Jsons] Empty or null JSON string");
      return new HashMap<>();
    }
    
    try {
      return M.readValue(s, Map.class);
    } catch (Exception e) {
      System.err.println("[Jsons] Failed to parse JSON: " + s + " - " + e.getMessage());
      // 기본 맵 반환
      Map<String, Object> errorMap = new HashMap<>();
      errorMap.put("error", "JSON parsing failed");
      errorMap.put("original", s);
      return errorMap;
    }
  }
}