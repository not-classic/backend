package com.notclassic.content.domain;

import com.notclassic.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.Map;

/** Bloc éditorial de la page OUR MINDSET (type HERO, TEXT, QUOTE, IMAGE, VIDEO, VALUES). */
@Getter
@Setter
@Entity
@Table(name = "mindset_block")
@NoArgsConstructor
public class MindsetBlock extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(AccessLevel.NONE)
    private Long id;

    @Column(nullable = false, length = 20)
    private String type;

    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, String> title;

    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, String> body;

    @Column(name = "media_url")
    private String mediaUrl;

    @Column(length = 160)
    private String attribution;

    @Column(nullable = false)
    private int position;

    @Column(nullable = false)
    private boolean active = true;
}
