package com.docmind.service;

import com.docmind.entity.ChatMessage;
import com.docmind.entity.Conversation;
import com.docmind.entity.MessageType;
import com.docmind.repository.ChatMessageRepository;
import com.docmind.repository.ConversationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class JpaChatMemory implements ChatMemory {

    private static final int MAX_HISTORY_MESSAGES = 10;

    private final ChatMessageRepository chatMessageRepository;
    private final ConversationRepository conversationRepository;

    @Override
    @Transactional
    public void add(String conversationId, List<Message> messages) {
        if (messages == null || messages.isEmpty()) {
            return;
        }

        Conversation conversation = conversationRepository.findById(conversationId).orElse(null);
        if (conversation == null) {
            log.warn("Conversation {} not found when saving chat memory; skipping persistence.", conversationId);
            return;
        }

        for (Message message : messages) {
            MessageType type = switch (message.getMessageType()) {
                case USER -> MessageType.USER;
                case ASSISTANT -> MessageType.ASSISTANT;
                case SYSTEM -> MessageType.SYSTEM;
                default -> MessageType.USER;
            };

            ChatMessage entity = ChatMessage.builder()
                    .conversation(conversation)
                    .messageType(type)
                    .content(message.getText() != null ? message.getText() : "")
                    .createdAt(LocalDateTime.now())
                    .build();

            chatMessageRepository.save(entity);
        }

        conversation.setUpdatedAt(LocalDateTime.now());
        conversationRepository.save(conversation);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Message> get(String conversationId) {
        List<ChatMessage> dbMessages = chatMessageRepository.findLastNMessages(conversationId, MAX_HISTORY_MESSAGES);
        if (dbMessages == null || dbMessages.isEmpty()) {
            return Collections.emptyList();
        }

        // Reverse from DESC query order into chronological ASC order for LLM context
        List<ChatMessage> chronological = new ArrayList<>(dbMessages);
        Collections.reverse(chronological);

        List<Message> springAiMessages = new ArrayList<>(chronological.size());
        for (ChatMessage msg : chronological) {
            switch (msg.getMessageType()) {
                case USER -> springAiMessages.add(new UserMessage(msg.getContent()));
                case ASSISTANT -> springAiMessages.add(new AssistantMessage(msg.getContent()));
                case SYSTEM -> springAiMessages.add(new SystemMessage(msg.getContent()));
            }
        }
        return springAiMessages;
    }

    @Override
    @Transactional
    public void clear(String conversationId) {
        chatMessageRepository.deleteByConversation_Id(conversationId);
    }
}
