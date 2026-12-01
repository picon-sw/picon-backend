package cloud.picon.backend.domain.request.entity;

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

@Entity
@Table(name = "request_edit_item", uniqueConstraints = @UniqueConstraint(
        name = "uk_request_edit_item_request_edit_item", columnNames = {"request_id", "edit_item"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RequestEditItem extends BaseCreatedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "request_edit_item_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "request_id", nullable = false, foreignKey = @ForeignKey(name = "fk_request_edit_item_request"))
    private Request request;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "edit_item", nullable = false, length = 20)
    private EditItem editItem;

    public RequestEditItem(Request request, EditItem editItem) {
        this.request = request;
        this.editItem = editItem;
    }
}
