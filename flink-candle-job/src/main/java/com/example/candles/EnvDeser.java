package com.example.candles;

import market.EnvelopeOuterClass.Envelope;
import org.apache.flink.api.common.serialization.DeserializationSchema;
import org.apache.flink.api.common.typeinfo.TypeInformation;

public class EnvDeser implements DeserializationSchema<Envelope> {
  @Override public Envelope deserialize(byte[] message) throws java.io.IOException {
    return Envelope.parseFrom(message);
  }
  @Override public boolean isEndOfStream(Envelope next) { return false; }
  @Override public TypeInformation<Envelope> getProducedType() {
    return TypeInformation.of(Envelope.class);
  }
}
