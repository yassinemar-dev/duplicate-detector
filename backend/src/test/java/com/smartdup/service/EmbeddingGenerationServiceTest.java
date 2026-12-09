package com.smartdup.service;

import com.smartdup.dto.CustomerEmbeddingResponse;
import com.smartdup.dto.EmbeddingGenerationStatus;
import com.smartdup.entity.Customer;
import com.smartdup.entity.RecordEmbedding;
import com.smartdup.exception.EmbeddingUnavailableException;
import com.smartdup.exception.ResourceNotFoundException;
import com.smartdup.repository.CustomerRepository;
import com.smartdup.repository.RecordEmbeddingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmbeddingGenerationServiceTest {

    private static final String MODEL = "nomic-embed-text";
    private static final String TEXT = "name: lucie marie\ncity: paris";
    private static final String HASH = "a".repeat(64);
    private static final String OLD_HASH = "b".repeat(64);

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private RecordEmbeddingRepository embeddingRepository;

    @Mock
    private TextRepresentationBuilder textRepresentationBuilder;

    @Mock
    private ContentHashService contentHashService;

    @Mock
    private EmbeddingService embeddingService;

    private EmbeddingGenerationService service;

    @BeforeEach
    void setUp() {
        service = new EmbeddingGenerationService(
                customerRepository,
                embeddingRepository,
                textRepresentationBuilder,
                contentHashService,
                embeddingService,
                MODEL);
    }

    @Test
    void skipsWhenActiveHashMatchesCurrentContent() {
        Customer customer = customer(1L);
        RecordEmbedding active = embedding(1L, HASH, 1L, true, vector());
        when(customerRepository.findById(1L)).thenReturn(Optional.of(customer));
        when(textRepresentationBuilder.build(customer)).thenReturn(TEXT);
        when(contentHashService.sha256(TEXT)).thenReturn(HASH);
        when(embeddingRepository.findByCustomerIdAndModelAndActiveTrue(1L, MODEL))
                .thenReturn(Optional.of(active));

        CustomerEmbeddingResponse result = service.generateForCustomer(1L);

        assertThat(result.status()).isEqualTo(EmbeddingGenerationStatus.SKIPPED);
        assertThat(result.contentHash()).isEqualTo(HASH);
        verify(embeddingService, never()).embed(anyString());
        verify(embeddingRepository, never()).saveAndFlush(any(RecordEmbedding.class));
    }

    @Test
    void generatesAndStoresNewVersionWhenContentChanged() {
        Customer customer = customer(1L);
        RecordEmbedding active = embedding(10L, OLD_HASH, 2L, true, vector());
        float[] newVector = vector();

        when(customerRepository.findById(1L)).thenReturn(Optional.of(customer));
        when(textRepresentationBuilder.build(customer)).thenReturn(TEXT);
        when(contentHashService.sha256(TEXT)).thenReturn(HASH);
        when(embeddingRepository.findByCustomerIdAndModelAndActiveTrue(1L, MODEL))
                .thenReturn(Optional.of(active));
        when(embeddingRepository.findByCustomerIdAndModelAndContentHash(1L, MODEL, HASH))
                .thenReturn(Optional.empty());
        when(embeddingRepository.findMaxEntityVersion(1L, MODEL)).thenReturn(2L);
        when(embeddingService.embed(TEXT)).thenReturn(newVector);
        when(embeddingRepository.saveAndFlush(any(RecordEmbedding.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CustomerEmbeddingResponse result = service.generateForCustomer(1L);

        assertThat(result.status()).isEqualTo(EmbeddingGenerationStatus.GENERATED);
        assertThat(result.dimensions()).isEqualTo(768);
        assertThat(active.isActive()).isFalse();
        verify(embeddingRepository).flush();

        ArgumentCaptor<RecordEmbedding> captor = ArgumentCaptor.forClass(RecordEmbedding.class);
        verify(embeddingRepository).saveAndFlush(captor.capture());
        RecordEmbedding saved = captor.getValue();
        assertThat(saved.getCustomerId()).isEqualTo(1L);
        assertThat(saved.getProductId()).isNull();
        assertThat(saved.getModel()).isEqualTo(MODEL);
        assertThat(saved.getDimensions()).isEqualTo((short) 768);
        assertThat(saved.getContentHash()).isEqualTo(HASH);
        assertThat(saved.getEntityVersion()).isEqualTo(3L);
        assertThat(saved.isActive()).isTrue();
        assertThat(saved.getEmbedding()).isEqualTo(newVector);
    }

    @Test
    void reusesExistingVectorWhenContentRevertsToPreviousVersion() {
        Customer customer = customer(1L);
        RecordEmbedding active = embedding(10L, OLD_HASH, 2L, true, vector());
        RecordEmbedding previous = embedding(5L, HASH, 1L, false, vector());

        when(customerRepository.findById(1L)).thenReturn(Optional.of(customer));
        when(textRepresentationBuilder.build(customer)).thenReturn(TEXT);
        when(contentHashService.sha256(TEXT)).thenReturn(HASH);
        when(embeddingRepository.findByCustomerIdAndModelAndActiveTrue(1L, MODEL))
                .thenReturn(Optional.of(active));
        when(embeddingRepository.findByCustomerIdAndModelAndContentHash(1L, MODEL, HASH))
                .thenReturn(Optional.of(previous));
        when(embeddingRepository.findMaxEntityVersion(1L, MODEL)).thenReturn(2L);
        when(embeddingRepository.saveAndFlush(any(RecordEmbedding.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CustomerEmbeddingResponse result = service.generateForCustomer(1L);

        assertThat(result.status()).isEqualTo(EmbeddingGenerationStatus.REUSED);
        assertThat(result.entityVersion()).isEqualTo(3L);
        assertThat(active.isActive()).isFalse();
        assertThat(previous.isActive()).isTrue();
        assertThat(previous.getEntityVersion()).isEqualTo(3L);
        verify(embeddingService, never()).embed(anyString());
    }

    @Test
    void leavesPreviousActiveEmbeddingUntouchedWhenProviderFails() {
        Customer customer = customer(1L);
        RecordEmbedding active = embedding(10L, OLD_HASH, 1L, true, vector());

        when(customerRepository.findById(1L)).thenReturn(Optional.of(customer));
        when(textRepresentationBuilder.build(customer)).thenReturn(TEXT);
        when(contentHashService.sha256(TEXT)).thenReturn(HASH);
        when(embeddingRepository.findByCustomerIdAndModelAndActiveTrue(1L, MODEL))
                .thenReturn(Optional.of(active));
        when(embeddingRepository.findByCustomerIdAndModelAndContentHash(1L, MODEL, HASH))
                .thenReturn(Optional.empty());
        when(embeddingRepository.findMaxEntityVersion(1L, MODEL)).thenReturn(1L);
        when(embeddingService.embed(TEXT))
                .thenThrow(new EmbeddingUnavailableException("Ollama down"));

        assertThatThrownBy(() -> service.generateForCustomer(1L))
                .isInstanceOf(EmbeddingUnavailableException.class)
                .hasMessageContaining("Ollama down");

        assertThat(active.isActive()).isTrue();
        verify(embeddingRepository, never()).saveAndFlush(any(RecordEmbedding.class));
    }

    @Test
    void rejectsUnknownCustomer() {
        when(customerRepository.findById(anyLong())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.generateForCustomer(999L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("999");

        verify(embeddingService, never()).embed(anyString());
    }

    private static Customer customer(long id) {
        Customer customer = new Customer("Lucie Marie", "lucie@example.fr",
                "0228179413", "chemin de Moulin", "Paris", false, null);
        ReflectionTestUtils.setField(customer, "id", id);
        return customer;
    }

    private static RecordEmbedding embedding(long id,
                                             String hash,
                                             long version,
                                             boolean active,
                                             float[] vector) {
        RecordEmbedding embedding = new RecordEmbedding(
                1L, null, MODEL, (short) vector.length, hash, version, active, vector);
        ReflectionTestUtils.setField(embedding, "id", id);
        return embedding;
    }

    private static float[] vector() {
        float[] vector = new float[768];
        Arrays.fill(vector, 0.1f);
        return vector;
    }
}
