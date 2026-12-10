package testapp;

import com.jki.common.entity.base.BaseEntity;
import jakarta.persistence.Entity;

@Entity
public class Note extends BaseEntity {

    private String text;

    protected Note() {
    }

    public Note(String text) {
        this.text = text;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }
}
