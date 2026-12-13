package io.github.cansuukorkmmaz.shopsense.cart;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CartItemRepository extends JpaRepository<CartItem, Long> {

    @Query("""
            select ci from CartItem ci
            join fetch ci.product p
            join fetch p.category
            where ci.user.id = :userId
            order by ci.id
            """)
    List<CartItem> findByUserId(@Param("userId") Long userId);

    @Query("select ci.product.id from CartItem ci where ci.user.id = :userId order by ci.product.id")
    List<Long> findProductIdsByUserId(@Param("userId") Long userId);

    Optional<CartItem> findByUserIdAndProductId(Long userId, Long productId);

    @Modifying
    @Query("delete from CartItem ci where ci.user.id = :userId")
    void deleteByUserId(@Param("userId") Long userId);
}
