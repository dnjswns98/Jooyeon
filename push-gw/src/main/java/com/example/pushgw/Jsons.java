package com.example.pushgw;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import java.util.Map;

public final class Jsons {
  private static final ObjectMapper M = new ObjectMapper()
      .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

  private Jsons(){}

  public static String stringify(Object v) {
    try {
      return M.writeValueAsString(v);
    } catch (JsonProcessingException e) {
      throw new RuntimeException(e);
    }
  }

  @SuppressWarnings("unchecked")
  public static Map<String,Object> parseMap(String s) {
    try {
      return M.readValue(s, Map.class);
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }
}