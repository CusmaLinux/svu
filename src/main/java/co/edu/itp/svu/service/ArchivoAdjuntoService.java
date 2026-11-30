package co.edu.itp.svu.service;

import co.edu.itp.svu.config.ApplicationProperties;
import co.edu.itp.svu.domain.ArchivoAdjunto;
import co.edu.itp.svu.domain.Pqrs;
import co.edu.itp.svu.domain.Respuesta;
import co.edu.itp.svu.repository.ArchivoAdjuntoRepository;
import co.edu.itp.svu.repository.AttachmentPublicationVisibilityRepository;
import co.edu.itp.svu.repository.PqrsRepository;
import co.edu.itp.svu.repository.RespuestaRepository;
import co.edu.itp.svu.security.PqrsAuthorizationService;
import co.edu.itp.svu.service.dto.ArchivoAdjuntoDTO;
import co.edu.itp.svu.service.mapper.ArchivoAdjuntoMapper;
import co.edu.itp.svu.service.storage.AttachmentStorage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Service Implementation for managing
 * {@link co.edu.itp.svu.domain.ArchivoAdjunto}.
 */
@Service
public class ArchivoAdjuntoService {

    private static final Logger LOG = LoggerFactory.getLogger(ArchivoAdjuntoService.class);

    private final ArchivoAdjuntoRepository archivoAdjuntoRepository;

    private final ArchivoAdjuntoMapper archivoAdjuntoMapper;
    private final AttachmentPublicationVisibilityRepository attachmentVisibility;
    private final PqrsRepository pqrsRepository;
    private final RespuestaRepository respuestaRepository;
    private final PqrsAuthorizationService authorization;
    private final AttachmentStorage storage;

    private final String uploadDir;

    public ArchivoAdjuntoService(
        ArchivoAdjuntoRepository archivoAdjuntoRepository,
        ArchivoAdjuntoMapper archivoAdjuntoMapper,
        AttachmentPublicationVisibilityRepository attachmentVisibility,
        ApplicationProperties appProperties,
        PqrsRepository pqrsRepository,
        RespuestaRepository respuestaRepository,
        PqrsAuthorizationService authorization,
        AttachmentStorage storage
    ) {
        this.archivoAdjuntoRepository = archivoAdjuntoRepository;
        this.archivoAdjuntoMapper = archivoAdjuntoMapper;
        this.attachmentVisibility = attachmentVisibility;
        this.pqrsRepository = pqrsRepository;
        this.respuestaRepository = respuestaRepository;
        this.authorization = authorization;
        this.storage = storage;
        this.uploadDir = appProperties.getFile().getUploadDir();
    }

    @Transactional(readOnly = true)
    public Page<ArchivoAdjuntoDTO> search(String criteria, Pageable pageable) {
        throw new AccessDeniedException("Context-free attachment search is disabled");
    }

    /**
     * Save a archivoAdjunto.
     *
     * @param archivoAdjuntoDTO the entity to save.
     * @return the persisted entity.
     */
    public ArchivoAdjuntoDTO save(ArchivoAdjuntoDTO archivoAdjuntoDTO) {
        throw new AccessDeniedException("Context-free attachment creation is disabled");
    }

    /**
     * Update a archivoAdjunto.
     *
     * @param archivoAdjuntoDTO the entity to save.
     * @return the persisted entity.
     */
    public ArchivoAdjuntoDTO update(ArchivoAdjuntoDTO archivoAdjuntoDTO) {
        throw new AccessDeniedException("Context-free attachment update is disabled");
    }

    /**
     * Partially update a archivoAdjunto.
     *
     * @param archivoAdjuntoDTO the entity to update partially.
     * @return the persisted entity.
     */
    public Optional<ArchivoAdjuntoDTO> partialUpdate(ArchivoAdjuntoDTO archivoAdjuntoDTO) {
        throw new AccessDeniedException("Context-free attachment update is disabled");
    }

    /**
     * Get all the archivoAdjuntos.
     *
     * @return the list of entities.
     */
    public List<ArchivoAdjuntoDTO> findAll() {
        throw new AccessDeniedException("Context-free attachment listing is disabled");
    }

    /**
     * Get one archivoAdjunto by id.
     *
     * @param id the id of the entity.
     * @return the entity.
     */
    public Optional<ArchivoAdjuntoDTO> findOne(String id) {
        throw new AccessDeniedException("Context-free attachment lookup is disabled");
    }

    /**
     * Delete the archivoAdjunto by id.
     *
     * @param id the id of the entity.
     */
    public void delete(String id) {
        throw new AccessDeniedException("Context-free attachment deletion is disabled");
    }

    /**
     * Delete the archivoAdjunto by urlArchivo.
     *
     * @param urlArchivo the urlArchivo of the entity.
     */
    public void deleteByFileURL(String fileURL) {
        throw new AccessDeniedException("Context-free attachment deletion is disabled");
    }

    public File downloadFile(String fileName) throws IOException {
        throw new AccessDeniedException("Context-free physical attachment download is disabled");
    }

    public ContextualDownload openForCase(String caseId, String attachmentId, String citizenToken) throws IOException {
        ArchivoAdjunto attachment = archivoAdjuntoRepository
            .findById(attachmentId)
            .orElseThrow(() -> new AccessDeniedException("Attachment unavailable"));
        Pqrs pqrs = pqrsRepository.findById(caseId).orElseThrow(() -> new AccessDeniedException("Case unavailable"));
        boolean citizen = citizenToken != null;
        if (citizen) {
            Pqrs tokenCase = pqrsRepository
                .findByAccessToken(citizenToken)
                .orElseThrow(() -> new AccessDeniedException("Case unavailable"));
            if (!Objects.equals(tokenCase.getId(), pqrs.getId())) throw new AccessDeniedException("Attachment unavailable");
        } else {
            authorization.checkCaseReadAccess(pqrs);
        }
        if (!attachmentVisibility.isVisible(attachmentId)) throw new AccessDeniedException("Attachment unavailable");
        boolean directMember = attachment.getPqrsAttachment() != null && Objects.equals(attachment.getPqrsAttachment().getId(), caseId);
        boolean responseMember = false;
        if (attachment.getResponseAttachment() != null) {
            Respuesta response = respuestaRepository.findById(attachment.getResponseAttachment().getId()).orElse(null);
            responseMember = response != null && response.getPqrs() != null && Objects.equals(response.getPqrs().getId(), caseId);
        }
        boolean member = attachment.getResponseAttachment() == null ? directMember : directMember && responseMember;
        if (!member) throw new AccessDeniedException("Attachment unavailable");
        InputStream stream = storage.open(attachment.getUrlArchivo());
        return new ContextualDownload(stream, attachment.getNombre());
    }

    public ContextualDownload openForCitizenToken(String citizenToken, String attachmentId) throws IOException {
        Pqrs pqrs = pqrsRepository.findByAccessToken(citizenToken).orElseThrow(() -> new AccessDeniedException("Case unavailable"));
        return openForCase(pqrs.getId(), attachmentId, citizenToken);
    }

    public record ContextualDownload(InputStream stream, String filename) {}

    private ArchivoAdjuntoDTO toPresentationDto(ArchivoAdjunto attachment) {
        ArchivoAdjuntoDTO dto = archivoAdjuntoMapper.toDto(attachment);
        if (attachmentVisibility.isManaged(attachment.getId())) dto.setUrlArchivo(null);
        return dto;
    }

    public void deleteFile(String fileName) throws IOException {
        throw new AccessDeniedException("Context-free physical attachment deletion is disabled");
    }

    public ArchivoAdjuntoDTO saveFile(MultipartFile file) {
        throw new AccessDeniedException("Independent attachment upload is disabled");
    }

    public ArchivoAdjunto saveFileMetadata(MultipartFile file) {
        throw new AccessDeniedException("Independent attachment preparation is disabled");
    }

    private ArchivoAdjuntoDTO convertToDTO(ArchivoAdjunto archivo) {
        ArchivoAdjuntoDTO dto = new ArchivoAdjuntoDTO();
        dto.setId(archivo.getId());
        dto.setNombre(archivo.getNombre());
        dto.setTipo(archivo.getTipo());
        dto.setUrlArchivo(archivo.getUrlArchivo());
        dto.setFechaSubida(archivo.getFechaSubida());
        return dto;
    }
}
