package com.het.docmind.service;

import com.het.docmind.entity.ChatMessage;
import com.het.docmind.entity.Conversation;
import com.het.docmind.entity.MessageType;
import com.het.docmind.repository.ChatMessageRepository;
import com.het.docmind.repository.ConversationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

@Service
@Slf4j
@RequiredArgsConstructor
public class JpaChatMemory implements ChatMemory {
    private final ChatMessageRepository chatMessageRepository;

    private final ChatMemoryRepository chatMemoryRepository;
    private final ConversationRepository conversationRepository;

    @Transactional
    @Override
    public void add(String conversationId, List<Message> messages) {

        if(messages==null || messages.isEmpty()){
            return;
        }

        // get or create a new conversation

        Conversation conversation = conversationRepository.findById(conversationId)
                .orElseGet(() -> {
                    log.warn("Conversation {} not found when adding messages. Creating placeholder.", conversationId);
                    return conversationRepository.save(
                            Conversation.builder()
                                    .id(conversationId)
                                    .title("New Conversation")
                                    .createdAt(LocalDateTime.now())
                                    .updatedAt(LocalDateTime.now())
                                    .build()
                    );
                });

        for(Message message: messages){
            MessageType type = switch (message.getMessageType()){
                case USER -> MessageType.USER;
                case ASSISTANT -> MessageType.ASSISTANT;
                case SYSTEM -> MessageType.SYSTEM;
                default -> MessageType.USER;
            };

            ChatMessage chatMessage = ChatMessage.builder()
                    .conversation(conversation)
                    .messageType(type)
                    .content(message.getText())
                    .createdAt(LocalDateTime.now())
                    .build();

            chatMessageRepository.save(chatMessage);
        }

        conversation.setUpdatedAt(LocalDateTime.now());
        conversationRepository.save(conversation);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Message> get(String conversationId) {

//        List<ChatMessage> all = chatMessageRepository.findAll();
        List<ChatMessage> all = chatMessageRepository.findLastNMessages(conversationId, 10);
        if(all==null || all.isEmpty()){
            return Collections.emptyList();
        }

//        Collections.reverse(all);
        all.sort(Comparator.comparing(ChatMessage::getCreatedAt)
                .thenComparing(ChatMessage::getId));

        List<Message> springAiMessages = new ArrayList<>();
        for(ChatMessage chatMessage: all){
            switch (chatMessage.getMessageType()){
                case USER -> springAiMessages.add(new UserMessage(chatMessage.getContent()));
                case ASSISTANT -> springAiMessages.add(new AssistantMessage(chatMessage.getContent()));
                case SYSTEM -> springAiMessages.add(new SystemMessage(chatMessage.getContent()));
            }
        }

        return springAiMessages;
    }

    @Override
    public void clear(String conversationId) {
        chatMessageRepository.deleteByConversation_Id(conversationId);
    }
}
