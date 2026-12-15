package cloud.picon.backend.domain.member.repository;

import cloud.picon.backend.domain.member.entity.MemberMood;
import cloud.picon.backend.domain.mood.Mood;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface MemberMoodRepository extends JpaRepository<MemberMood, Long> {
    List<MemberMood> findAllByMemberId(long memberId);

    @Query("select mm.mood from MemberMood mm where mm.member.id = :memberId order by mm.id")
    List<Mood> findMoodsByMemberId(@Param("memberId") long memberId);
}