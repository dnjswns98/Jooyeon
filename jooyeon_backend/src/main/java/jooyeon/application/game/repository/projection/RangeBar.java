package jooyeon.application.game.repository.projection;

import java.time.LocalDate;
import jooyeon.application.game.entity.GameStocks.Sector;

public interface RangeBar {
    String getCode();
    Sector getSector();
    Long getOpen();
    Long getClose();
    Long getHigh();
    Long getLow();
}