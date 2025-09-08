package jooyeon.application.game.repository;

import jooyeon.application.game.entity.GameStocks;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GameStockRepository extends JpaRepository<GameStocks, String> {

}