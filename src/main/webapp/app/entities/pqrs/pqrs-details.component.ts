import { type Ref, computed, defineComponent, inject, onMounted, ref, watch } from 'vue';
import { useI18n } from 'vue-i18n';
import { useRoute, useRouter } from 'vue-router';

import { PqrsStatus } from '@/constants';
import PqrsService from './pqrs.service';
import useDataUtils from '@/shared/data/data-utils.service';
import { useDateFormat } from '@/shared/composables';
import { type IPqrs } from '@/shared/model/pqrs.model';
import { useAlertService } from '@/shared/alert/alert.service';
import { useAccountStore } from '@/shared/config/store/account-store';

import PqrsActionsSidebar from './sidebar.vue';
import ResponseItem from '@/entities/respuesta/response-item.vue';
import AttachmentList from '@/entities/archivo-adjunto/attachment-list.vue';
import { Authority } from '@/shared/security/authority';

export default defineComponent({
  compatConfig: { MODE: 3 },
  name: 'PqrsDetails',
  components: {
    sidebar: PqrsActionsSidebar,
    'response-item': ResponseItem,
    'attachment-list': AttachmentList,
  },
  setup() {
    const { t } = useI18n();
    const dateFormat = useDateFormat();
    const pqrsService = inject('pqrsService', () => new PqrsService());
    const alertService = inject('alertService', () => useAlertService(), true);
    const { formatDateLong } = useDateFormat();
    const pqrsIdFromRoute = computed(() => route.params.pqrsId as string);
    const loading = ref(false);
    const isConsultOffice = ref(false);
    const accountStore = useAccountStore();

    const dataUtils = useDataUtils();

    const route = useRoute();
    const router = useRouter();

    const previousState = () => router.go(-1);
    const pqrs: Ref<IPqrs | null> = ref(null);
    const suggestOffice: Ref<string | null> = ref(null);

    const isConfirmCloseModalVisible = ref(false);
    const isAskOfficeModalVisible = ref(false);
    const isAssistedRecoveryModalVisible = ref(false);
    const assistedRecoveryUrl = ref('');
    const isAssistedRecoveryBusy = ref(false);
    const confirmCloseModalRef = ref(null);

    const statusClass = computed(() => {
      if (!pqrs.value?.estado) return 'status-default';
      switch (pqrs.value.estado.toUpperCase()) {
        case PqrsStatus.Pending:
          return 'status-open';
        case PqrsStatus.Resolved:
          return 'status-closed';
        case PqrsStatus.InProcess:
          return 'status-in-progress';
        default:
          return 'status-default';
      }
    });

    const retrievePqrs = async (id: string | string[]) => {
      if (!id) {
        pqrs.value = null;
        alertService.showError('PQRS ID is missing');
        return;
      }
      loading.value = true;
      try {
        const res = await pqrsService().find(id);
        pqrs.value = res;
      } catch (error: any) {
        alertService.showHttpError(error.response);
      } finally {
        loading.value = false;
      }
    };

    const askOffice = async () => {
      if (pqrs.value && pqrs.value.id) {
        isConsultOffice.value = true;
        isAskOfficeModalVisible.value = true;
        try {
          const result = await pqrsService().askOffice(pqrs.value.id);
          suggestOffice.value = result.data;
        } catch (error: any) {
          alertService.showHttpError(error.response);
        } finally {
          isConsultOffice.value = false;
        }
      }
    };

    const assignSuggestedOffice = async () => {
      if (pqrs.value && pqrs.value.id && suggestOffice.value) {
        try {
          const result = await pqrsService().assignOffice(pqrs.value.id, suggestOffice.value);
          if (pqrs.value.oficinaResponder) {
            pqrs.value.oficinaResponder.nombre = result.data.oficinaResponder.nombre;
          }
          alertService.showSuccess('La PQRS fue asignada a la oficina correctamente');
        } catch (error: any) {
          alertService.showHttpError(error.response);
        }
      }
    };

    const toggleStatusPqrs = async () => {
      if (pqrs.value && pqrs.value.id) {
        let newState: string;
        let successMessageKey: string;

        if (pqrs.value.estado === PqrsStatus.Resolved) {
          newState = PqrsStatus.InProcess;
          successMessageKey = 'ventanillaUnicaApp.pqrs.messages.inProgresSuccess';
        } else {
          newState = PqrsStatus.Resolved;
          successMessageKey = 'ventanillaUnicaApp.pqrs.messages.resolvedSuccess';
        }

        const pqrsToUpdate: IPqrs = {
          ...pqrs.value,
          estado: newState,
        };

        try {
          const result = await pqrsService().update(pqrsToUpdate);
          pqrs.value = result;
          alertService.showSuccess(t(successMessageKey));
        } catch (error: any) {
          if (error.response) {
            alertService.showHttpError(error.response);
          } else {
            alertService.showError(t('ventanillaUnicaApp.pqrs.messages.resolvedError'));
          }
        }
      }
    };

    const openConfirmCloseModal = () => {
      isConfirmCloseModalVisible.value = true;
    };

    const handleConfirmClose = async () => {
      await confirmClosePqrs();
    };

    const confirmClosePqrs = async () => {
      if (pqrs.value && pqrs.value.id) {
        const pqrsToUpdate: IPqrs = {
          ...pqrs.value,
          estado: PqrsStatus.Closed,
        };

        try {
          const result = await pqrsService().update(pqrsToUpdate);
          pqrs.value = result;
          alertService.showSuccess(t('ventanillaUnicaApp.pqrs.messages.closedSuccess'));
          isConfirmCloseModalVisible.value = false;
        } catch (error: any) {
          if (error.response) {
            alertService.showHttpError(error.response);
          } else {
            alertService.showError(t('ventanillaUnicaApp.pqrs.messages.closeError'));
          }
        }
      }
    };

    onMounted(async () => {
      const pqrsId: string | string[] = route.params.pqrsId;
      if (pqrsId) {
        await retrievePqrs(pqrsId);
      } else {
        alertService.showError(t('ventanillaUnicaApp.pqrs.messages.notFound'));
        previousState();
      }
    });

    watch(
      pqrsIdFromRoute,
      async (newId, oldId) => {
        if (newId && newId !== oldId) {
          await retrievePqrs(newId);
        }
      },
      { immediate: false },
    );

    const isAdmin = computed(() => {
      return accountStore.authenticated && accountStore.userIdentity?.authorities?.includes(Authority.ADMIN);
    });

    const canAssistedRecovery = computed(
      () =>
        accountStore.authenticated &&
        accountStore.userIdentity?.authorities?.some(authority => [Authority.ADMIN, Authority.FRONT_DESK_CS].includes(authority)),
    );

    const requestAssistedRecovery = () => {
      assistedRecoveryUrl.value = '';
      isAssistedRecoveryModalVisible.value = true;
    };

    const confirmAssistedRecovery = async () => {
      if (!canAssistedRecovery.value || !pqrs.value?.id || isAssistedRecoveryBusy.value) return;
      isAssistedRecoveryBusy.value = true;
      try {
        const result = await pqrsService().assistedAccessRecovery(pqrs.value.id);
        assistedRecoveryUrl.value = `${window.location.origin}/public/pqrs/track#${encodeURIComponent(result.accessToken)}`;
        isAssistedRecoveryModalVisible.value = false;
        alertService.showSuccess('Se renovó el acceso. Entregue el enlace únicamente al titular cuya identidad verificó.');
      } catch (error: any) {
        alertService.showHttpError(error.response);
      } finally {
        isAssistedRecoveryBusy.value = false;
      }
    };

    const closeAssistedRecoveryResult = () => {
      assistedRecoveryUrl.value = '';
    };

    return {
      ...dateFormat,
      alertService,
      pqrs,
      isAdmin,
      canAssistedRecovery,
      isAssistedRecoveryModalVisible,
      isAssistedRecoveryBusy,
      assistedRecoveryUrl,
      requestAssistedRecovery,
      confirmAssistedRecovery,
      closeAssistedRecoveryResult,
      PqrsStatus,
      isConfirmCloseModalVisible,
      isAskOfficeModalVisible,
      confirmCloseModalRef,
      openConfirmCloseModal,
      handleConfirmClose,
      assignSuggestedOffice,
      suggestOffice,
      pqrsId: pqrsIdFromRoute,
      loading,
      isConsultOffice,
      statusClass,

      ...dataUtils,

      previousState,
      t$: useI18n().t,
      t,
      formatDateLong,
      toggleStatusPqrs,
      askOffice,
    };
  },
});
