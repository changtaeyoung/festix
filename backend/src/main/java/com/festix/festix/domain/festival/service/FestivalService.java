package com.festix.festix.domain.festival.service;

import com.festix.festix.domain.festival.dto.FestivalResponse;
import com.festix.festix.domain.festival.entity.Festival;
import com.festix.festix.domain.festival.exception.FestivalNotFoundException;
import com.festix.festix.domain.festival.exception.FestivalNotOpenException;
import com.festix.festix.domain.festival.repository.FestivalRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FestivalService {

    private final FestivalRepository festivalRepository;
    private final Clock clock;

    public List<FestivalResponse> getFestivals() {
        LocalDateTime now = LocalDateTime.now(clock);
        return festivalRepository.findAllByOrderByEventDateAscIdAsc().stream()
                .map(festival -> FestivalResponse.from(festival, now))
                .toList();
    }

    public FestivalResponse getFestival(Long festivalId) {
        return FestivalResponse.from(findFestival(festivalId), LocalDateTime.now(clock));
    }

    /**
     * 좌석 선점 진입 전에 호출하는 서버측 오픈 검사. 오픈 시각 정각은 오픈으로 본다.
     */
    public void assertTicketOpen(Long festivalId) {
        Festival festival = findFestival(festivalId);
        if (!festival.isOpen(LocalDateTime.now(clock))) {
            throw new FestivalNotOpenException(festivalId, festival.getTicketOpenAt());
        }
    }

    private Festival findFestival(Long festivalId) {
        return festivalRepository.findById(festivalId)
                .orElseThrow(() -> new FestivalNotFoundException(festivalId));
    }
}
