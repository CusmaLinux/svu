<template>
  <b-container>
    <b-card no-body class="shadow-lg rounded-lg overflow-hidden border-0">
      <div class="p-4 p-md-5">
        <!-- Header -->
        <div class="d-flex flex-column flex-md-row justify-content-between align-items-start align-items-md-center mb-4">
          <h1 class="h4 font-weight-bold text-dark mb-3 mb-md-0">
            {{ pqrs?.titulo }}
            <span class="text-muted font-weight-normal">#{{ pqrs?.fileNumber }}</span>
          </h1>
          <b-button v-if="canAssistedRecovery" variant="outline-primary" @click="requestAssistedRecovery">
            <font-awesome-icon icon="key" class="mr-1" /> Recuperar acceso ciudadano
          </b-button>
        </div>

        <!-- Main Content -->
        <b-row>
          <!-- Left Column -->
          <b-col md>
            <!-- General Information Card -->
            <div class="bg-white p-4 rounded shadow-sm border mb-4">
              <h2 class="h5 font-weight-bold text-dark mb-4"><font-awesome-icon icon="circle-info" /> Información General</h2>
              <div>
                <div class="mb-3">
                  <p class="small font-weight-bold text-muted mb-1">Descripción</p>
                  <p class="text-dark mb-0">{{ pqrs?.descripcion }}</p>
                </div>
                <hr />
                <b-row class="my-3">
                  <b-col sm="6" class="mb-3 mb-sm-0">
                    <p class="small font-weight-bold text-muted mb-1">Fecha de Creación</p>
                    <p class="text-dark mb-0">{{ formatDateLong(pqrs?.fechaCreacion) }}</p>
                  </b-col>
                  <b-col sm="6">
                    <p class="small font-weight-bold text-muted mb-1">Fecha Límite de Respuesta</p>
                    <b-badge variant="warning" pill class="font-weight-bold px-2 py-1">
                      {{ formatDateLong(pqrs?.fechaLimiteRespuesta) }}
                    </b-badge>
                  </b-col>
                </b-row>
                <hr />
                <b-row class="mt-3">
                  <b-col sm="6" class="mb-3 mb-sm-0">
                    <p class="small font-weight-bold text-muted mb-1">Estado</p>
                    <b-badge pill class="d-inline-flex align-items-center font-weight-bold px-2 py-1" :class="statusClass">
                      <font-awesome-icon icon="clock" class="mr-1" />
                      {{ pqrs?.estado }}
                    </b-badge>
                  </b-col>
                  <b-col sm="6">
                    <p class="small font-weight-bold text-muted mb-1">Oficina Responsable</p>
                    <div v-if="pqrs?.oficinaResponder">
                      <router-link v-if="isAdmin" :to="{ name: 'OficinaView', params: { oficinaId: pqrs.oficinaResponder.id } }">
                        {{ pqrs.oficinaResponder.nombre || pqrs.oficinaResponder.id }}
                      </router-link>
                      <span v-else>
                        {{ pqrs.oficinaResponder.nombre || pqrs.oficinaResponder.id }}
                      </span>
                    </div>
                  </b-col>
                </b-row>
              </div>
            </div>

            <!-- Attachments of pqrs -->
            <div v-if="pqrs?._transientAttachments" class="bg-white p-4 rounded shadow-sm border mb-4">
              <b-list-group>
                <attachment-list :attachments="pqrs._transientAttachments" :case-id="pqrs.id"></attachment-list>
              </b-list-group>
              <p class="small text-muted mt-3">Total: {{ pqrs._transientAttachments.length }} archivos</p>
            </div>

            <!-- Responses of pqrs -->
            <div v-if="pqrs?._transientResponses" class="bg-white p-4 rounded shadow-sm border">
              <b-list-group>
                <strong class="mb-4"><font-awesome-icon icon="comment" /> <span>Historial de Comunicación </span></strong>
                <div v-for="response in pqrs._transientResponses" :key="response.id">
                  <response-item :response="response" :case-id="pqrs.id"></response-item>
                </div>
              </b-list-group>
            </div>
          </b-col>

          <!-- Right Column (Actions) -->
          <b-col v-can="['view', 'sidebar']" md="4" class="mt-4 mt-md-0">
            <sidebar
              v-if="pqrs"
              :pqrs="pqrs"
              @toggle-status="toggleStatusPqrs"
              @ask-office="askOffice"
              @open-close-modal="openConfirmCloseModal"
            />
          </b-col>
        </b-row>
      </div>
    </b-card>
    <b-modal
      id="askOfficeModal"
      v-model="isAskOfficeModalVisible"
      title="Sugerencias de oficina"
      @ok.prevent="assignSuggestedOffice"
      :ok-title="isAssigningOffice ? 'Asignando…' : 'Asignar oficina'"
      :ok-disabled="isConsultOffice || isAssigningOffice || !selectedOffice"
      :cancel-disabled="isAssigningOffice"
      :no-close-on-backdrop="isAssigningOffice"
      :no-close-on-esc="isAssigningOffice"
      :hide-header-close="isAssigningOffice"
      :cancel-title="t('entity.action.cancel')"
      centered
    >
      <p v-if="isConsultOffice" role="status"><b-spinner small /> Consultando sugerencias…</p>
      <p v-else-if="officeSuggestionError" role="alert">El servicio de sugerencias no está disponible.</p>
      <p v-else-if="!officeSuggestions?.offices.length">No hay sugerencias disponibles para esta PQRS.</p>
      <fieldset v-else :disabled="isAssigningOffice">
        <legend class="h6">Seleccione la oficina responsable</legend>
        <p v-if="officeSuggestions.requiresReview">Revise las opciones antes de asignar la PQRS.</p>
        <div v-for="office in officeSuggestions.offices" :key="office.officeId" class="form-check mb-2">
          <label class="form-check-label">
            <input v-model="selectedOfficeId" type="radio" class="form-check-input" name="suggested-office" :value="office.officeId" />
            {{ office.officeName }} ({{
              Intl.NumberFormat('es-CO', { style: 'percent', maximumFractionDigits: 1 }).format(office.probability)
            }})
          </label>
        </div>
      </fieldset>
      <p v-if="officeAssignmentError" class="text-danger" role="alert">No se pudo asignar la oficina. Intente de nuevo.</p>
      <router-link
        v-if="!isConsultOffice && !isAssigningOffice"
        :to="{ name: 'PqrsEdit', params: { pqrsId } }"
        @click="isAskOfficeModalVisible = false"
      >
        Elegir una oficina manualmente
      </router-link>
    </b-modal>
    <b-modal
      v-model="isAssistedRecoveryModalVisible"
      title="Recuperación asistida de acceso"
      :ok-title="isAssistedRecoveryBusy ? 'Procesando…' : 'Confirmo verificación institucional'"
      :ok-disabled="isAssistedRecoveryBusy"
      :cancel-title="t('entity.action.cancel')"
      @ok.prevent="confirmAssistedRecovery"
      centered
    >
      <p>
        Confirme únicamente si verificó la titularidad conforme al procedimiento institucional vigente. SVU no define documentos ni
        criterios de identidad.
      </p>
      <p>Al continuar, el token anterior dejará de funcionar y se generará un enlace nuevo para entregar al titular verificado.</p>
    </b-modal>
    <b-modal
      :visible="!!assistedRecoveryUrl"
      title="Enlace de acceso renovado"
      :ok-title="t('entity.action.close')"
      ok-only
      @ok="closeAssistedRecoveryResult"
      @hidden="closeAssistedRecoveryResult"
      centered
    >
      <p>Entregue este enlace únicamente al titular verificado:</p>
      <b-form-input :value="assistedRecoveryUrl" readonly aria-label="Enlace renovado de acceso ciudadano" />
    </b-modal>
    <b-modal
      id="confirmClosePqrsModal"
      ref="confirmCloseModalRef"
      v-model="isConfirmCloseModalVisible"
      :title="t('ventanillaUnicaApp.pqrs.messages.confirmClosePqrs')"
      @ok="handleConfirmClose"
      :ok-title="t('entity.action.confirm')"
      ok-variant="danger"
      :cancel-title="t('entity.action.cancel')"
      cancel-variant="secondary"
      centered
    >
      <p v-text="t('ventanillaUnicaApp.pqrs.messages.messageClosePqrs')"></p>
    </b-modal>
  </b-container>
</template>

<script lang="ts" src="./pqrs-details.component.ts"></script>

<style scoped>
.bg-white.p-4 {
  background-color: #fff !important;
}

.status-open {
  background-color: #ffc107;
  color: #000;
}
.status-in-progress {
  background-color: #0dcaf0;
}
.status-closed {
  background-color: #5cb85c;
}
.status-default {
  background-color: #6c757d;
}

.badge {
  font-size: 14px;
}
</style>
