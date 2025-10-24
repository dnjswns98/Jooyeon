// proto.js
// Lightweight decoder for market.Envelope and CandleUpdate using protobufjs/light (reflection-enabled)
import protobuf from 'protobufjs/light'

// Static JSON descriptor compiled from tick.proto (fields only used here)
const descriptor = {
  nested: {
    market: {
      nested: {
        EventType: {
          values: { TRADE: 0, QUOTE: 1, AUCTION: 2, HALT: 3, ORDERBOOK: 4 }
        },
        Trade: {
          fields: {
            symbol: { type: 'string', id: 1 },
            ts: { type: 'int64', id: 2 },
            price: { type: 'int64', id: 3 },
            volume: { type: 'int64', id: 4 },
            side: { type: 'string', id: 5 },
            prdyVrssSign: { type: 'string', id: 6 },
            changePercent: { type: 'string', id: 7 },
            change: { type: 'int64', id: 8 },
            acmlVol: { type: 'int64', id: 9 },
            acmlTrPbmn: { type: 'int64', id: 10 },
            cttr: { type: 'string', id: 11 }

          }
        },
        QuoteL1: {
          fields: {
            symbol: { type: 'string', id: 1 },
            ts: { type: 'int64', id: 2 },
            ask: { type: 'int64', id: 3 },
            bid: { type: 'int64', id: 4 },
            askSz: { type: 'int64', id: 5 },
            bidSz: { type: 'int64', id: 6 }
          }
        },
        Auction: {
          fields: {
            symbol: { type: 'string', id: 1 },
            ts: { type: 'int64', id: 2 },
            estPx: { type: 'int64', id: 3 },
            estVol: { type: 'int64', id: 4 }
          }
        },
        Halt: {
          fields: {
            symbol: { type: 'string', id: 1 },
            ts: { type: 'int64', id: 2 },
            status: { type: 'string', id: 3 },
            reason: { type: 'string', id: 4 }
          }
        },
        OrderBookL5: {
          fields: {
            symbol: { type: 'string', id: 1 },
            ts: { type: 'int64', id: 2 },
            asks: { rule: 'repeated', type: 'int64', id: 3 },
            askSzs: { rule: 'repeated', type: 'int64', id: 4 },
            bids: { rule: 'repeated', type: 'int64', id: 5 },
            bidSzs: { rule: 'repeated', type: 'int64', id: 6 },
            isSnapshot: { type: 'bool', id: 7 }
          }
        },
        Envelope: {
          fields: {
            schema_version: { type: 'string', id: 1 },
            vendor: { type: 'string', id: 2 },
            tr_id: { type: 'string', id: 3 },
            type: { type: 'EventType', id: 4 },
            trade: { type: 'Trade', id: 10 },
            quote: { type: 'QuoteL1', id: 11 },
            auc: { type: 'Auction', id: 12 },
            halt: { type: 'Halt', id: 13 },
            order_book_l5: { type: 'OrderBookL5', id: 14 },
            attrs: { keyType: 'string', type: 'string', id: 20 }
          }
        },
        CandleUpdate: {
          fields: {
            symbol: { type: 'string', id: 1 },
            timeframe: { type: 'string', id: 2 },
            windowStart: { type: 'int64', id: 3 },
            windowEnd: { type: 'int64', id: 4 },
            open: { type: 'int64', id: 5 },
            high: { type: 'int64', id: 6 },
            low: { type: 'int64', id: 7 },
            close: { type: 'int64', id: 8 },
            volume: { type: 'int64', id: 9 },
            isFinal: { type: 'bool', id: 10 },
            wm: { type: 'int64', id: 11 }
          }
        }
      }
    }
  }
}

const root = protobuf.Root.fromJSON(descriptor)
const Envelope = root.lookupType('market.Envelope')
const CandleUpdate = root.lookupType('market.CandleUpdate')

export function tryDecodeEnvelope(uint8) {
  try {
    const msg = Envelope.decode(uint8)
    return Envelope.toObject(msg, { longs: Number, enums: String })
  } catch {
    return null
  }
}

export function tryDecodeCandle(uint8) {
  try {
    const msg = CandleUpdate.decode(uint8)
    return CandleUpdate.toObject(msg, { longs: Number })
  } catch {
    return null
  }
}
