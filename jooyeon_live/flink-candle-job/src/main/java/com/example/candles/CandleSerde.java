package com.example.candles;

import market.EnvelopeOuterClass.CandleUpdate;
import org.apache.flink.api.common.serialization.SerializationSchema;

public class CandleSerde implements SerializationSchema<CandleUpdate> {
  @Override public byte[] serialize(CandleUpdate element) { return element.toByteArray(); }
}
