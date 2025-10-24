package jooyeon.application.trading.repository;

import jooyeon.application.trading.entity.IsMarket;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface IsMarketRepository extends JpaRepository<IsMarket, UUID> {
}
