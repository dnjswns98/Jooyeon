package com.example.pushgw;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.core.type.TypeReference;

import java.util.Map;

public class Jsons {
  private static final ObjectMapper M = new ObjectMapper();
  public static String toJson(Object o) {
    try { return M.writeValueAsString(o); } catch (Exception e) { throw new RuntimeException(e); }
  }
  public static Map<String,Object> parseMap(String s) {
    try { return M.readValue(s, new TypeReference<Map<String,Object>>(){}); } catch (Exception e) { throw new RuntimeException(e); }
  }
}
