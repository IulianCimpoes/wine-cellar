package com.example.winecellar.winery;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "winery")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Winery {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;
    private String country;

    @Version
    @Column(nullable = false)
    private Long version;
}
