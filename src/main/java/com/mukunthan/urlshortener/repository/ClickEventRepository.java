package com.mukunthan.urlshortener.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Collection;
import org.springframework.data.jpa.repository.Modifying;
import com.mukunthan.urlshortener.model.ClickEvent;

public interface ClickEventRepository extends JpaRepository<ClickEvent, Long> {

    long countByShortCode(String shortCode);
    @Modifying
@Query("delete from ClickEvent c where c.shortCode = :code")
void deleteByShortCode(@Param("code") String code);

@Query("select c.shortCode as shortCode, count(c) as total "
     + "from ClickEvent c where c.shortCode in :codes group by c.shortCode")
List<ClickCountView> countByShortCodes(@Param("codes") Collection<String> codes);

interface ClickCountView {
    String getShortCode();
    Long getTotal();
}

    @Query(value = """
            SELECT to_char(clicked_at AT TIME ZONE 'UTC', 'YYYY-MM-DD') AS day,
                   COUNT(*) AS clicks
            FROM click_event
            WHERE short_code = :code
            GROUP BY day
            ORDER BY day
            """, nativeQuery = true)
    List<DailyClicksView> clicksPerDay(@Param("code") String code);

    interface DailyClicksView {
        String getDay();
        Long getClicks();
    }
}