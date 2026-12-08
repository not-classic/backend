package com.notclassic.catalog.infrastructure;

import com.notclassic.catalog.domain.Collection;
import com.notclassic.catalog.domain.CollectionProduct;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface CollectionRepository extends JpaRepository<Collection, Long> {

    @Query("""
            select c from Collection c
            where c.active = true and (c.endDate is null or c.endDate >= current_date)
            order by c.featured desc, c.position asc, c.launchDate desc nulls last, c.id desc
            """)
    List<Collection> findVisible(Pageable pageable);

    Optional<Collection> findBySlugAndActiveTrue(String slug);

    List<Collection> findAllByOrderByPositionAscIdAsc();

    boolean existsBySlug(String slug);

    boolean existsBySlugAndIdNot(String slug, Long id);

    @Query("select cp from CollectionProduct cp join fetch cp.collection where cp.product.id = :productId")
    List<CollectionProduct> findEntriesByProductId(Long productId);

    @Query("select cp from CollectionProduct cp join fetch cp.collection where cp.product.id in :productIds")
    List<CollectionProduct> findEntriesByProductIds(java.util.Collection<Long> productIds);
}
