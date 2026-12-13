package io.github.cansuukorkmmaz.shopsense.catalog;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductRepository extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product> {

    @Override
    @EntityGraph(attributePaths = "category")
    Page<Product> findAll(Specification<Product> spec, Pageable pageable);

    @EntityGraph(attributePaths = "category")
    Optional<Product> findWithCategoryById(Long id);

    boolean existsBySku(String sku);

    @EntityGraph(attributePaths = "category")
    List<Product> findAllBySkuIn(Collection<String> skus);

    @EntityGraph(attributePaths = "category")
    List<Product> findAllByIdIn(Collection<Long> ids);

    /** Locks the rows so concurrent checkouts cannot oversell (ordered by id to avoid deadlocks). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Product p where p.id in :ids order by p.id")
    List<Product> findAllByIdForUpdate(@Param("ids") Collection<Long> ids);

    @EntityGraph(attributePaths = "category")
    @Query("""
            select p from Product p
            where p.active = true and p.stock > 0
            order by p.createdAt desc, p.id asc
            """)
    List<Product> findNewestPurchasable(Pageable pageable);

    @EntityGraph(attributePaths = "category")
    @Query("""
            select p from Product p
            where p.active = true and p.stock > 0 and p.category.id = :categoryId and p.id <> :excludedId
            order by p.id
            """)
    List<Product> findPurchasableInCategory(@Param("categoryId") Long categoryId,
                                            @Param("excludedId") Long excludedId, Pageable pageable);
}
