package jooyeon.application.game.repository.projection;

import jooyeon.application.game.entity.GameStocks.Sector;

public interface RangeBar {
    String getCode();
    Sector getSector();
    String getName();
    Long getOpen();
    Long getClose();
    Long getHigh();
    Long getLow();
}