package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.TableAudit;
import com.mayureshpatel.pfdataservice.domain.transaction.Tag;
import com.mayureshpatel.pfdataservice.domain.user.User;
import com.mayureshpatel.pfdataservice.dto.transaction.tags.TagCreateRequest;
import com.mayureshpatel.pfdataservice.dto.transaction.tags.TagDto;
import com.mayureshpatel.pfdataservice.dto.transaction.tags.TagUpdateRequest;
import com.mayureshpatel.pfdataservice.exception.ResourceNotFoundException;
import com.mayureshpatel.pfdataservice.mapper.TagDtoMapper;
import com.mayureshpatel.pfdataservice.repository.tag.TagRepository;
import com.mayureshpatel.pfdataservice.repository.transaction.TransactionRepository;
import com.mayureshpatel.pfdataservice.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TagService {

    private static final String TAG_NOT_FOUND = "Tag not found";

    private final TagRepository tagRepository;
    private final UserRepository userRepository;
    private final TransactionRepository transactionRepository;

    public List<TagDto> getTags(Long userId) {
        return tagRepository.findAllByUserId(userId).stream()
                .map(TagDtoMapper::toDto)
                .toList();
    }

    @Transactional
    public Long createTag(Long userId, TagCreateRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Tag tag = Tag.builder()
                .userId(user.getId())
                .name(request.getName())
                .color(request.getColor())
                .audit(TableAudit.insertAudit(user))
                .build();

        return tagRepository.insertAndReturnId(tag);
    }

    @Transactional
    public int updateTag(Long userId, TagUpdateRequest request) {
        Tag tag = tagRepository.findById(request.getId())
                .orElseThrow(() -> new ResourceNotFoundException(TAG_NOT_FOUND));

        if (!tag.getUserId().equals(userId)) {
            throw new AccessDeniedException("You do not own this tag");
        }

        Tag updated = tag.toBuilder()
                .name(request.getName())
                .color(request.getColor())
                .build();

        return tagRepository.update(updated);
    }

    @Transactional
    public void deleteTag(Long userId, Long tagId) {
        Tag tag = tagRepository.findById(tagId)
                .orElseThrow(() -> new ResourceNotFoundException(TAG_NOT_FOUND));

        if (!tag.getUserId().equals(userId)) {
            throw new AccessDeniedException("You do not own this tag");
        }

        tagRepository.deleteById(tagId, userId);
    }

    @Transactional
    public void assignToTransaction(Long userId, Long tagId, Long transactionId) {
        tagRepository.findById(tagId, userId)
                .orElseThrow(() -> new ResourceNotFoundException(TAG_NOT_FOUND));
        transactionRepository.findById(transactionId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Transaction not found"));

        tagRepository.insertTransactionTag(transactionId, tagId);
    }

    @Transactional
    public void removeFromTransaction(Long userId, Long tagId, Long transactionId) {
        tagRepository.findById(tagId, userId)
                .orElseThrow(() -> new ResourceNotFoundException(TAG_NOT_FOUND));
        transactionRepository.findById(transactionId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Transaction not found"));

        tagRepository.deleteTransactionTag(transactionId, tagId);
    }
}
