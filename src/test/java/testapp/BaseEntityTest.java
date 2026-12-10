package testapp;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

// 테스트에 @Transactional을 붙이지 않는다. 호출마다 DB에서 다시 읽어야 저장된 값을 본다.
@SpringBootTest
class BaseEntityTest {

    @Autowired
    NoteRepository repository;

    private Note reload(Note note) {
        return repository.findById(note.getId()).orElseThrow();
    }

    @Test
    void savingAssignsIdAndBothTimestamps() {
        LocalDateTime before = LocalDateTime.now().minusSeconds(1);

        Note saved = reload(repository.saveAndFlush(new Note("first")));

        LocalDateTime after = LocalDateTime.now().plusSeconds(1);
        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getCreatedDateTime()).isBetween(before, after);
        assertThat(saved.getUpdatedDateTime()).isBetween(before, after);
    }

    @Test
    void twoEntitiesGetDifferentIds() {
        Note first = repository.saveAndFlush(new Note("first"));
        Note second = repository.saveAndFlush(new Note("second"));

        assertThat(first.getId()).isNotEqualTo(second.getId());
    }

    @Test
    void updatingKeepsCreatedTimeAndMovesUpdatedTime() throws InterruptedException {
        Note created = reload(repository.saveAndFlush(new Note("first")));
        Thread.sleep(20);

        created.setText("second");
        repository.saveAndFlush(created);
        Note updated = reload(created);

        assertThat(updated.getText()).isEqualTo("second");
        assertThat(updated.getCreatedDateTime()).isEqualTo(created.getCreatedDateTime());
        assertThat(updated.getUpdatedDateTime()).isAfter(created.getUpdatedDateTime());
    }

    @Test
    void savingWithoutChangesDoesNotMoveUpdatedTime() throws InterruptedException {
        Note created = reload(repository.saveAndFlush(new Note("first")));
        Thread.sleep(20);

        repository.saveAndFlush(created);

        assertThat(reload(created).getUpdatedDateTime()).isEqualTo(created.getUpdatedDateTime());
    }

    @Test
    void createdTimeInTheDatabaseCannotBeOverwritten() {
        Note created = reload(repository.saveAndFlush(new Note("first")));
        LocalDateTime original = created.getCreatedDateTime();

        created.setCreatedDateTime(original.minusYears(1));
        created.setText("second");
        repository.saveAndFlush(created);

        assertThat(reload(created).getCreatedDateTime()).isEqualTo(original);
    }
}
