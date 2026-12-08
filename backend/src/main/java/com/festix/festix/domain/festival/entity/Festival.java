package com.festix.festix.domain.festival.entity;

import com.festix.festix.domain.seat.entity.Seat;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "festival")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class Festival {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(name = "event_date", nullable = false)
    private LocalDate eventDate;

    @Column(nullable = false, length = 300)
    private String location;

    @Column(name = "ticket_open_at", nullable = false)
    private LocalDateTime ticketOpenAt;

    @Builder.Default
    @OneToMany(mappedBy = "festival")
    private List<Seat> seats = new ArrayList<>();

    /** 오픈 시각 정각부터 오픈된 것으로 본다(경계 포함). */
    public boolean isOpen(LocalDateTime now) {
        return !now.isBefore(ticketOpenAt);
    }
}
