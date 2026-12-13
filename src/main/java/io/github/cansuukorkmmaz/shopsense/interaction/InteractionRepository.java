package io.github.cansuukorkmmaz.shopsense.interaction;

import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InteractionRepository extends JpaRepository<Interaction, Long> {

    /** Product IDs ranked by total interaction weight since {@code since} (purchasable products only). */
    @Query("""
            select i.product.id from Interaction i
            where i.createdAt >= :since and i.product.active = true and i.product.stock > 0
            group by i.product.id
            order by sum(i.weight) desc, i.product.id asc
            """)
    List<Long> findTrendingProductIds(@Param("since") Instant since, Pageable pageable);

    long countByUserId(Long userId);

    List<Interaction> findByUserIdOrderByIdAsc(Long userId);
}
