package jooyeon.application.stock.repository;

import jooyeon.application.stock.entity.Holding;
import jooyeon.application.stock.entity.id.HoldingId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface HoldingRepository extends JpaRepository<Holding, HoldingId> {
    Optional<Holding> findByUser_UserIdAndStock_StockCode(Long userId, String stockCode);
}
