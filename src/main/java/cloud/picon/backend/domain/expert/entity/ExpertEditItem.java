package cloud.picon.backend.domain.expert.entity;

import cloud.picon.backend.domain.edititem.EditItem;
import cloud.picon.backend.global.entity.BaseCreatedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

// 전문가가 할 수 있는 보정 항목. 보정 요청서의 항목(request_edit_item)과 겹치는 개수로 작가를 추천함
@Entity
@Table(name = "expert_edit_item", uniqueConstraints = @UniqueConstraint(
        name = "uk_expert_edit_item_member_edit_item", columnNames = {"member_id", "edit_item"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ExpertEditItem extends BaseCreatedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "expert_edit_item_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false, foreignKey = @ForeignKey(name = "fk_expert_edit_item_expert"))
    private Expert expert;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "edit_item", nullable = false, length = 20)
    private EditItem editItem;

    public ExpertEditItem(Expert expert, EditItem editItem) {
        this.expert = expert;
        this.editItem = editItem;
    }
}
