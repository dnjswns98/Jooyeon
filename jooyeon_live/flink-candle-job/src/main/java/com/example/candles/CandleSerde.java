package com.example.candles;

import market.EnvelopeOuterClass.Candle;
import org.apache.flink.api.common.serialization.SerializationSchema;

public class CandleSerde implements SerializationSchema<Candle> {
  @Override public byte[] serialize(Candle element) { return element.toByteArray(); }
}
