package co.edu.itp.svu.web.rest;

import co.edu.itp.svu.repository.PqrsRepository;
import co.edu.itp.svu.security.recaptcha.ValidateRecaptcha;
import co.edu.itp.svu.service.ArchivoAdjuntoService;
import co.edu.itp.svu.service.PqrsService;
import co.edu.itp.svu.service.dto.CreateSatisfactionSurveyDTO;
import co.edu.itp.svu.service.dto.PqrsDTO;
import co.edu.itp.svu.service.dto.api.PublicPqrsDTO;
import co.edu.itp.svu.service.dto.api.PublicResponseDTO;
import co.edu.itp.svu.web.rest.errors.BadRequestAlertException;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.InputStreamResource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import tech.jhipster.web.util.HeaderUtil;
import tech.jhipster.web.util.PaginationUtil;
import tech.jhipster.web.util.ResponseUtil;

/**
 * REST controller for managing {@link co.edu.itp.svu.domain.Pqrs}.
 */
@RestController
@RequestMapping("/api")
public class PqrsResource {

    private static final Logger LOG = LoggerFactory.getLogger(PqrsResource.class);

    private static final String ENTITY_NAME = "pqrs";

    @Value("${jhipster.clientApp.name}")
    private String applicationName;

    @Value("${svu.attachments.secure-writers-enabled:true}")
    private boolean secureAttachmentWritersEnabled;

    private final PqrsService pqrsService;
    private final ArchivoAdjuntoService archivoAdjuntoService;

    private final PqrsRepository pqrsRepository;

    public PqrsResource(PqrsService pqrsService, PqrsRepository pqrsRepository, ArchivoAdjuntoService archivoAdjuntoService) {
        this.pqrsService = pqrsService;
        this.pqrsRepository = pqrsRepository;
        this.archivoAdjuntoService = archivoAdjuntoService;
    }

    /**
     * {@code PATCH  /pqrs/:id} : Partial updates given fields of an existing pqrs,
     * field will ignore if it is null
     *
     * @param id      the id of the pqrsDTO to save.
     * @param pqrsDTO the pqrsDTO to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body
     *         the updated pqrsDTO,
     *         or with status {@code 400 (Bad Request)} if the pqrsDTO is not valid,
     *         or with status {@code 404 (Not Found)} if the pqrsDTO is not found,
     *         or with status {@code 500 (Internal Server Error)} if the pqrsDTO
     *         couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PatchMapping(value = "/pqrs/{id}", consumes = { "application/json", "application/merge-patch+json" })
    public ResponseEntity<PqrsDTO> partialUpdatePqrs(
        @PathVariable(value = "id", required = false) final String id,
        @NotNull @RequestBody PqrsDTO pqrsDTO
    ) throws URISyntaxException {
        LOG.debug("REST request to partial update Pqrs partially : {}, {}", id, pqrsDTO);
        if (pqrsDTO.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, pqrsDTO.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        if (!pqrsRepository.existsById(id)) {
            throw new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound");
        }

        Optional<PqrsDTO> result = pqrsService.partialUpdate(pqrsDTO);

        return ResponseUtil.wrapOrNotFound(result, HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, pqrsDTO.getId()));
    }

    /**
     * {@code GET  /pqrs} : get all the pqrs.
     *
     * @param pageable the pagination information.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and the list
     *         of pqrs in body.
     */
    @GetMapping("/pqrs")
    public ResponseEntity<List<PqrsDTO>> getAllPqrs(
        @RequestParam(defaultValue = "CERRADA", required = false) String state,
        @RequestParam(required = false) String idOffice,
        @RequestParam(name = "date", required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate date,
        @ParameterObject Pageable pageable
    ) {
        LOG.debug("REST request to get a page of Pqrs");
        if (date == null) {
            date = LocalDate.now();
        }
        LocalDate deadline = date.plusDays(1);
        Page<PqrsDTO> page = pqrsService.findAll(state, idOffice, deadline, pageable);
        HttpHeaders headers = PaginationUtil.generatePaginationHttpHeaders(ServletUriComponentsBuilder.fromCurrentRequest(), page);
        return ResponseEntity.ok().headers(headers).body(page.getContent());
    }

    @GetMapping("/pqrs/search")
    public ResponseEntity<List<PqrsDTO>> searchPqrs(
        @RequestParam(required = false, defaultValue = "") String query,
        @ParameterObject Pageable pageable
    ) {
        LOG.debug("REST request to search for a page of Pqrs with query: {}", query);
        Page<PqrsDTO> page = pqrsService.search(query, pageable);
        HttpHeaders headers = PaginationUtil.generatePaginationHttpHeaders(ServletUriComponentsBuilder.fromCurrentRequest(), page);
        return ResponseEntity.ok().headers(headers).body(page.getContent());
    }

    /**
     * {@code GET  /pqrs/:id} : get the "id" pqrs.
     *
     * @param id the id of the pqrsDTO to retrieve.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body
     *         the pqrsDTO, or with status {@code 404 (Not Found)}.
     */
    @GetMapping("/pqrs/{id}")
    public ResponseEntity<PqrsDTO> getPqrs(@PathVariable("id") String id) {
        LOG.debug("REST request to get Pqrs : {}", id);
        Optional<PqrsDTO> pqrsDTO = pqrsService.findPqrsById(id);
        return ResponseUtil.wrapOrNotFound(pqrsDTO);
    }

    /**
     * {@code DELETE  /pqrs/:id} : delete the "id" pqrs.
     *
     * @param id the id of the pqrsDTO to delete.
     * @return the {@link ResponseEntity} with status {@code 204 (NO_CONTENT)}.
     */
    @DeleteMapping("/pqrs/{id}")
    public ResponseEntity<Void> deletePqrs(@PathVariable("id") String id) {
        LOG.debug("REST request to delete Pqrs : {}", id);
        pqrsService.delete(id);
        return ResponseEntity.noContent().headers(HeaderUtil.createEntityDeletionAlert(applicationName, true, ENTITY_NAME, id)).build();
    }

    /**
     * {@code POST  /pqrs} : Create a new pqrs.
     *
     * @param pqrsDTO the pqrsDTO to create.
     * @return the {@link ResponseEntity} with status {@code 201 (Created)} and with
     *         body the new pqrsDTO, or with status {@code 400 (Bad Request)} if the
     *         pqrs has already an ID.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PostMapping("/pqrs")
    public ResponseEntity<PqrsDTO> createPqrs(@Valid @RequestBody PqrsDTO pqrsDTO) throws IOException, URISyntaxException {
        LOG.debug("REST request to save Pqrs: {}", pqrsDTO);
        if (pqrsDTO.getId() != null) {
            throw new BadRequestAlertException("A new pqrs cannot already have an ID", ENTITY_NAME, "idexists");
        }
        PqrsDTO result = pqrsService.create(pqrsDTO);
        return ResponseEntity.created(new URI("/api/pqrs/" + result.getId()))
            .headers(HeaderUtil.createEntityCreationAlert(applicationName, true, ENTITY_NAME, result.getId()))
            .body(result);
    }

    /**
     * {@code PUT  /pqrs/:id} : Updates an existing pqrs.
     *
     * @param id      the id of the pqrsDTO to save.
     * @param pqrsDTO the pqrsDTO to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body
     *         the updated pqrsDTO,
     *         or with status {@code 400 (Bad Request)} if the pqrsDTO is not valid,
     *         or with status {@code 500 (Internal Server Error)} if the pqrsDTO
     *         couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PutMapping("/pqrs/{id}")
    public ResponseEntity<PqrsDTO> updatePqrs(@PathVariable String id, @Valid @RequestBody PqrsDTO pqrsDTO) {
        LOG.debug("REST request to update Pqrs: {}", pqrsDTO);
        pqrsDTO.setId(id);
        PqrsDTO result = pqrsService.update(pqrsDTO);
        return ResponseEntity.ok(result);
    }

    /**
     * {@code POST  /public/pqrs} : Create a new public pqrs.
     *
     * @param publicPqrsDTO the publicPqrsDTO to create.
     * @return the {@link ResponseEntity} with status {@code 201 (Created)} and with
     *         body the new publicPqrsDTO,
     *         or with status {@code 400 (Bad Request)} if the publicPqrsDTO is not
     *         valid.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PostMapping("/public/pqrs")
    @ValidateRecaptcha
    public ResponseEntity<PublicPqrsDTO> createPublicPqrs(@Valid @RequestBody PublicPqrsDTO publicPqrsDTO) throws URISyntaxException {
        if (publicPqrsDTO.getAccessToken() != null) {
            throw new BadRequestAlertException("A new public pqrs cannot already have an ID", "pqrs", "idexists");
        }
        PublicPqrsDTO result = pqrsService.createPublicPqrs(publicPqrsDTO);

        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(org.springframework.http.CacheControl.noStore()).body(result);
    }

    @PostMapping(value = "/public/pqrs", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ValidateRecaptcha
    public ResponseEntity<PublicPqrsDTO> createPublicPqrsMultipart(
        @RequestPart("pqrs") @Valid PublicPqrsDTO publicPqrsDTO,
        @RequestPart(value = "files", required = false) List<MultipartFile> files,
        @RequestHeader("Idempotency-Key") String requestKey
    ) throws URISyntaxException {
        requireSecureAttachmentWritersEnabled();
        if (publicPqrsDTO.getAccessToken() != null) {
            throw new BadRequestAlertException("A new public pqrs cannot already have an ID", "pqrs", "idexists");
        }
        PublicPqrsDTO result = pqrsService.createPublicPqrs(publicPqrsDTO, files, requestKey);
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(org.springframework.http.CacheControl.noStore()).body(result);
    }

    /**
     * {@code GET /public/pqrs/{access_token}} : get the public pqrs by access
     * token.
     *
     * @param access_token the access token of the publicPqrsDTO to retrieve.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body
     *         the publicPqrsDTO, or with status {@code 404 (Not Found)}.
     */
    @GetMapping("/public/pqrs/{access_token}")
    public ResponseEntity<PublicPqrsDTO> getPublicPqrsByAccessToken(@PathVariable("access_token") String access_token) {
        Optional<PublicPqrsDTO> publicPqrsDTO = pqrsService.findPublicPqrsByAccessToken(access_token);
        return publicPqrsDTO
            .map(dto -> ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore()).body(dto))
            .orElseGet(() -> ResponseEntity.notFound().cacheControl(org.springframework.http.CacheControl.noStore()).build());
    }

    /**
     * {@code POST /public/pqrs/{access_token}/responses} : Submit a new response to
     * a public pqrs.
     *
     * @param access_token      the access token of the Pqrs to respond to.
     * @param publicResponseDTO the publicResponseDTO to create.
     * @param files             optional list of files for the response.
     * @return the {@link ResponseEntity} with status {@code 201 (Created)} and with
     *         body the new publicResponseDTO.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PostMapping(value = "/public/pqrs/{access_token}/responses", consumes = { MediaType.MULTIPART_FORM_DATA_VALUE })
    @ValidateRecaptcha
    public ResponseEntity<PublicResponseDTO> submitPublicResponse(
        @PathVariable("access_token") String access_token,
        @RequestPart(value = "response") @Parameter(
            schema = @Schema(type = "string", format = "binary")
        ) PublicResponseDTO publicResponseDTO,
        @RequestPart(value = "files", required = false) List<MultipartFile> files,
        @RequestHeader("Idempotency-Key") String requestKey
    ) throws URISyntaxException {
        requireSecureAttachmentWritersEnabled();
        if (publicResponseDTO.getId() != null) {
            throw new BadRequestAlertException("A new public response cannot already have an ID", "publicResponse", "idexists");
        }
        PublicResponseDTO result = pqrsService.addPublicResponseToPqrs(access_token, publicResponseDTO, files, requestKey);

        return ResponseEntity.status(HttpStatus.CREATED)
            .headers(HeaderUtil.createEntityCreationAlert(applicationName, true, "pqrs", result.getId()))
            .body(result);
    }

    private void requireSecureAttachmentWritersEnabled() {
        if (!secureAttachmentWritersEnabled) throw new org.springframework.web.server.ResponseStatusException(
            HttpStatus.SERVICE_UNAVAILABLE,
            "Secure attachment writer is not enabled"
        );
    }

    @GetMapping("/pqrs/{id}/attachments/{attachmentId}")
    public ResponseEntity<InputStreamResource> downloadCaseAttachment(@PathVariable String id, @PathVariable String attachmentId)
        throws IOException {
        requireSecureAttachmentWritersEnabled();
        var download = archivoAdjuntoService.openForCase(id, attachmentId, null);
        return ResponseEntity.ok()
            .contentType(MediaType.APPLICATION_OCTET_STREAM)
            .header("X-Content-Type-Options", "nosniff")
            .header(HttpHeaders.CACHE_CONTROL, "no-store")
            .header(
                HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename(safeDownloadName(download.filename()), StandardCharsets.UTF_8).build().toString()
            )
            .body(new InputStreamResource(download.stream()));
    }

    @GetMapping("/public/pqrs/{access_token}/attachments/{attachmentId}")
    public ResponseEntity<InputStreamResource> downloadPublicCaseAttachment(
        @PathVariable String access_token,
        @PathVariable String attachmentId
    ) throws IOException {
        requireSecureAttachmentWritersEnabled();
        var download = archivoAdjuntoService.openForCitizenToken(access_token, attachmentId);
        return ResponseEntity.ok()
            .contentType(MediaType.APPLICATION_OCTET_STREAM)
            .header("X-Content-Type-Options", "nosniff")
            .header(HttpHeaders.CACHE_CONTROL, "no-store")
            .header(
                HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename(safeDownloadName(download.filename()), StandardCharsets.UTF_8).build().toString()
            )
            .body(new InputStreamResource(download.stream()));
    }

    private static String safeDownloadName(String filename) {
        if (filename == null || filename.isBlank()) return "adjunto";
        return filename.replaceAll("[\\r\\n\\p{Cntrl}]", "_");
    }

    /**
     * {@code GET /public/pqrs/consult/{fileNumber}} : Retrieves an access token for
     * a given file number
     * This endpoint is designed to be public.
     *
     * @param fileNumber the unique number of the file to consult.
     * @return the ResponseEntity with status 200 (OK) and the access token as a
     *         string in the body,
     *         or with status 404 (Not Found) if the file number does not exist.
     */
    @PostMapping(value = "/public/pqrs/access-recovery", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ValidateRecaptcha
    public ResponseEntity<Void> requestCitizenAccessRecovery(@RequestBody AccessRecoveryRequest request) {
        if (request.fileNumber() != null && request.fileNumber().length() <= 32) {
            pqrsService.requestCitizenAccessRecovery(request.fileNumber());
        }
        return ResponseEntity.accepted().cacheControl(org.springframework.http.CacheControl.noStore()).build();
    }

    @PostMapping("/public/pqrs/access-recovery/complete")
    public ResponseEntity<AccessRecoveryResult> completeCitizenAccessRecovery(@RequestBody AccessRecoveryCompletion request) {
        Optional<String> replacement = request.challenge() != null && request.challenge().length() <= 128
            ? pqrsService.completeCitizenAccessRecovery(request.challenge())
            : Optional.empty();
        return ResponseEntity.ok()
            .cacheControl(org.springframework.http.CacheControl.noStore())
            .body(new AccessRecoveryResult(replacement.orElse(null)));
    }

    @PostMapping("/pqrs/{id}/access-recovery/assisted")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyAuthority('ROLE_ADMIN','ROLE_FRONT_DESK_CS')")
    public ResponseEntity<AccessRecoveryResult> assistedCitizenAccessRecovery(
        @PathVariable String id,
        @RequestBody AccessRecoveryAssistance request
    ) {
        if (request == null || !request.institutionalVerificationCompleted()) return ResponseEntity.badRequest().build();
        return ResponseEntity.ok()
            .cacheControl(org.springframework.http.CacheControl.noStore())
            .body(new AccessRecoveryResult(pqrsService.assistedCitizenAccessRecovery(id, request.institutionalVerificationCompleted())));
    }

    public record AccessRecoveryRequest(String fileNumber) {}

    public record AccessRecoveryCompletion(String challenge) {}

    public record AccessRecoveryAssistance(boolean institutionalVerificationCompleted) {}

    public record AccessRecoveryResult(String accessToken) {}

    /**
     * {@code POST  /public/pqrs/{accessToken}/survey} : Submits a satisfaction survey for a given PQRS.
     *
     * @param accessToken the public access token of the PQRS.
     * @param surveyDTO the survey data to submit.
     * @return the {@link ResponseEntity} with status {@code 201 (Created)},
     * or with status {@code 404 (Not Found)} if the PQRS doesn't exist,
     * or with status {@code 409 (Conflict)} if a survey already exists or the PQRS is not resolved.
     */
    @PostMapping("/public/pqrs/{accessToken}/survey")
    public ResponseEntity<Void> submitSatisfactionSurvey(
        @PathVariable String accessToken,
        @Valid @RequestBody CreateSatisfactionSurveyDTO surveyDTO
    ) {
        pqrsService.saveSatisfactionSurvey(accessToken, surveyDTO);
        return ResponseEntity.status(HttpStatus.CREATED).headers(HeaderUtil.createAlert(applicationName, "survey.submitted", "")).build();
    }

    /**
     * {@code GET  /pqrs/{id}/suggest-office} : get the suggested office for the "id" pqrs.
     *
     * @param id the id of the pqrs to retrieve the suggestion for.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the suggested office name, or with status {@code 404 (Not Found)}.
     */
    @GetMapping("/pqrs/{id}/suggest-office")
    public ResponseEntity<String> suggestOffice(@PathVariable("id") String id) {
        LOG.debug("REST request to get suggested office for Pqrs : {}", id);
        String suggestedOffice = pqrsService.suggestOffice(id);
        return ResponseEntity.ok(suggestedOffice);
    }

    /**
     * {@code PUT  /pqrs/{id}/office} : Updates the office of an existing pqrs.
     *
     * @param id         the id of the pqrsDTO to update.
     * @param officeName the name of the new office.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated pqrsDTO,
     * or with status {@code 404 (Not Found)} if the pqrs is not found.
     */
    @PutMapping("/pqrs/{id}/office")
    public ResponseEntity<PqrsDTO> updatePqrsOffice(@PathVariable("id") String id, @RequestParam("officeName") String officeName) {
        LOG.debug("REST request to update office for Pqrs : {} with office {}", id, officeName);
        Optional<PqrsDTO> updatedPqrsDTO = pqrsService.updatePqrsOffice(id, officeName);
        return ResponseUtil.wrapOrNotFound(updatedPqrsDTO, HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, id));
    }
}
