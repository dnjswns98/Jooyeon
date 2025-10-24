package jooyeon.application.game.repository;

import jooyeon.application.game.entity.GameStocks;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface GameStockRepository extends JpaRepository<GameStocks, String> {

    @Query("""
        select s from GameStocks s
        where (:k = ''
               or s.stockCode like concat(:k, '%')
               or lower(s.name) like lower(concat(:k, '%'))
               or lower(s.name) like lower(concat('%', :k, '%')))
        order by
          case
            when s.stockCode = :k then 1
            when s.stockCode like concat(:k, '%') then 2
            when lower(s.name) like lower(concat(:k, '%')) then 3
            when lower(s.name) like lower(concat('%', :k, '%')) then 4
            else 5
          end,
          s.name asc
        """)
    List<GameStocks> searchByKeyword(@Param("k") String keywordNormalized);
}