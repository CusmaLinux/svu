import { defineComponent, ref, inject, type Ref } from 'vue';
import { useVuelidate } from '@vuelidate/core';
import { useValidation } from '@/shared/composables';
import { useRecaptcha } from '@/shared/composables/use-recaptcha';
import PqrsService from '@/entities/pqrs/pqrs.service';
import { useAlertService } from '@/shared/alert/alert.service';
import { type IPqrs, Pqrs } from '@/shared/model/pqrs.model';
import { helpers, email, maxLength } from '@vuelidate/validators';
import { useRouter } from 'vue-router';

export default defineComponent({
  name: 'ConsultRequirement',
  compatConfig: { MODE: 3 },
  setup() {
    const requirement: Ref<IPqrs> = ref(new Pqrs());
    const router = useRouter();
    const isConsulting = ref(false);
    const pqrsService = inject('pqrsService', () => new PqrsService());
    const alertService = inject('alertService', () => useAlertService(), true);
    const { getToken } = useRecaptcha();

    const validations = useValidation();
    const validationRules = {
      fileNumber: {
        required: validations.required('Es necesario añadir un número de radicado'),
        maxLength: validations.maxLength('El número de radicado no puede superar 32 caracteres', 32),
      },
      requesterEmail: {
        required: validations.required('Ingrese el correo asociado al expediente'),
        email: helpers.withMessage('Ingrese un correo electrónico válido', email),
        maxLength: helpers.withMessage('El correo no puede superar 254 caracteres', maxLength(254)),
      },
    };

    const consult = async (): Promise<void> => {
      try {
        if (isConsulting.value) {
          return;
        }

        isConsulting.value = true;

        if (requirement.value.fileNumber && requirement.value.requesterEmail) {
          const recaptchaToken = await getToken('consult_pulic_pqrs');
          const headers = { 'X-Recaptcha-Token': recaptchaToken };

          await pqrsService().requestAccessRecovery(requirement.value.fileNumber, requirement.value.requesterEmail, headers);
          alertService.showSuccess('Si el expediente tiene un correo asociado, recibirá instrucciones de recuperación.');
        }
      } catch (error: any) {
        alertService.showHttpError(error.response ?? 'Ocurrió un error inesperado.');
      } finally {
        isConsulting.value = false;
      }
    };

    const previousState = () => {
      router.go(-1);
    };

    const v$ = useVuelidate(validationRules, requirement as any);

    return { previousState, v$, isConsulting, consult };
  },
});
