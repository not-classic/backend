package com.notclassic.studio.infrastructure;

import com.notclassic.studio.domain.Design;
import com.notclassic.studio.domain.DesignStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface DesignRepository extends JpaRepository<Design, Long> {

    List<Design> findAllByOrderByUpdatedAtDesc();

    /** Bibliothèque publique : designs actifs, filtrés par code de zone compatible et/ou étiquette. */
    @Query(value = """
            select distinct d.* from design d
            left join design_zone dz on dz.design_id = d.id
            left join print_zone z on z.id = dz.print_zone_id
            where d.status = 'ACTIVE'
              and (cast(:zone as text) is null or z.code = :zone)
              and (cast(:garmentTypeId as bigint) is null or z.garment_type_id = :garmentTypeId)
              and (cast(:tag as text) is null or :tag = any(d.tags))
            order by d.id
            """, nativeQuery = true)
    List<Design> findLibrary(String zone, Long garmentTypeId, String tag);

    List<Design> findAllByStatus(DesignStatus status);

    @Query(value = "select exists(select 1 from design_placement where design_id = :designId)", nativeQuery = true)
    boolean isUsed(Long designId);
}
