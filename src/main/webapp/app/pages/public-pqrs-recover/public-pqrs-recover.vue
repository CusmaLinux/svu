<template>
  <main class="container mt-5">
    <h1>Recuperar acceso a una PQRSD</h1>
    <p>El enlace es de un solo uso y vence en 15 minutos.</p>
    <b-button :disabled="!challenge || isSubmitting" variant="primary" @click="completeRecovery"> Confirmar recuperación </b-button>
  </main>
</template>

<script lang="ts">
import { defineComponent, inject, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import PqrsService from '@/entities/pqrs/pqrs.service';
import { useAlertService } from '@/shared/alert/alert.service';

export default defineComponent({
  name: 'PublicPqrsRecover',
  setup() {
    const route = useRoute();
    const router = useRouter();
    const pqrsService = inject('pqrsService', () => new PqrsService());
    const alertService = inject('alertService', () => useAlertService(), true);
    const challenge = route.hash.startsWith('#challenge=') ? decodeURIComponent(route.hash.slice('#challenge='.length)) : '';
    const isSubmitting = ref(false);

    const completeRecovery = async () => {
      if (!challenge || isSubmitting.value) return;
      isSubmitting.value = true;
      try {
        const result = await pqrsService().completeAccessRecovery(challenge);
        if (result.accessToken) {
          await router.replace({ name: 'PublicPqrsTrackFromLink', hash: `#${encodeURIComponent(result.accessToken)}` });
        } else {
          alertService.showError('El enlace de recuperación venció o ya fue utilizado. Solicite uno nuevo.');
        }
      } catch (error: any) {
        alertService.showHttpError(error.response ?? 'No fue posible completar la recuperación.');
      } finally {
        isSubmitting.value = false;
      }
    };

    return { challenge, isSubmitting, completeRecovery };
  },
});
</script>
