package com.omnimemory;

import static org.assertj.core.api.Assertions.assertThat;

import com.omnimemory.conversation.Conversation;
import com.omnimemory.conversation.ConversationRepository;
import com.omnimemory.conversation.Message;
import com.omnimemory.conversation.MessageRepository;
import com.omnimemory.conversation.MessageRole;
import com.omnimemory.memory.Memory;
import com.omnimemory.memory.MemoryCategory;
import com.omnimemory.memory.MemoryRepository;
import com.omnimemory.memory.MemoryScope;
import com.omnimemory.project.Project;
import com.omnimemory.project.ProjectRepository;
import com.omnimemory.session.Session;
import com.omnimemory.session.SessionRepository;
import com.omnimemory.session.SessionStatus;
import com.omnimemory.user.User;
import com.omnimemory.user.UserRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
class PersistenceLayerTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private SessionRepository sessionRepository;

    @Autowired
    private ConversationRepository conversationRepository;

    @Autowired
    private MessageRepository messageRepository;

    @Autowired
    private MemoryRepository memoryRepository;

    @Test
    void persistsFullDomainGraphAndEnforcesUserScopedQueries() {
        User alice = userRepository.save(new User("alice", "alice@example.com", "hash-alice"));
        User bob = userRepository.save(new User("bob", "bob@example.com", "hash-bob"));

        assertThat(alice.getId()).isNotBlank();
        assertThat(alice.getCreatedAt()).isNotNull();

        Project aliceProject = projectRepository.save(new Project(alice, "OmniMemory", "Core backend"));
        projectRepository.save(new Project(bob, "BobSecret", "Private"));

        Session session = sessionRepository.save(new Session(alice, aliceProject, "CLAUDE"));
        assertThat(session.getStatus()).isEqualTo(SessionStatus.ACTIVE);

        Conversation conversation = conversationRepository.save(
                new Conversation(alice, aliceProject, session, "Architecture Review", "ext-123"));

        messageRepository.save(new Message(conversation, MessageRole.USER, "Use Java 25", 1));
        messageRepository.save(new Message(conversation, MessageRole.ASSISTANT, "Noted.", 2));

        memoryRepository.save(new Memory(
                alice,
                aliceProject,
                null,
                conversation,
                MemoryScope.PROJECT,
                MemoryCategory.DECISION,
                "Tech Stack",
                "Use Java 25, Spring Boot, and SQLite.",
                "java,sqlite",
                5));

        memoryRepository.save(new Memory(
                alice,
                null,
                null,
                null,
                MemoryScope.GLOBAL,
                MemoryCategory.PREFERENCE,
                "Concise responses",
                "Prefer concise technical explanations.",
                "style",
                4));

        List<Project> aliceProjects = projectRepository.findAllByUserIdOrderByCreatedAtDesc(alice.getId());
        assertThat(aliceProjects).hasSize(1);
        assertThat(aliceProjects.getFirst().getName()).isEqualTo("OmniMemory");
        assertThat(projectRepository.findByIdAndUserId(aliceProject.getId(), bob.getId())).isEmpty();

        List<Message> messages = messageRepository.findAllByConversationIdOrderBySequenceNumberAsc(conversation.getId());
        assertThat(messages).extracting(Message::getSequenceNumber).containsExactly(1, 2);

        List<Memory> projectMemories = memoryRepository
                .findAllByUserIdAndProjectIdAndActiveTrueOrderByImportanceDescUpdatedAtDesc(
                        alice.getId(), aliceProject.getId());
        assertThat(projectMemories).hasSize(1);
        assertThat(projectMemories.getFirst().getTitle()).isEqualTo("Tech Stack");

        List<Memory> globalMemories = memoryRepository
                .findAllByUserIdAndScopeAndActiveTrueOrderByImportanceDescUpdatedAtDesc(
                        alice.getId(), MemoryScope.GLOBAL);
        assertThat(globalMemories).hasSize(1);
    }
}
