package com.notclassic.content.infrastructure;

import com.notclassic.content.domain.SiteSetting;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SiteSettingRepository extends JpaRepository<SiteSetting, String> {

    List<SiteSetting> findAllByOrderByKeyAsc();

    List<SiteSetting> findAllByPublicValueTrueOrderByKeyAsc();
}
