/* tslint:disable max-line-length */
import { vitest } from 'vitest';
import { type MountingOptions, flushPromises, shallowMount } from '@vue/test-utils';
import sinon, { type SinonStubbedInstance } from 'sinon';
import { type RouteLocation } from 'vue-router';
import { AxiosHeaders } from 'axios';

import PqrsDetails from './pqrs-details.vue';
import PqrsService from './pqrs.service';
import AlertService from '@/shared/alert/alert.service';

type PqrsDetailsComponentType = InstanceType<typeof PqrsDetails>;

let route: Partial<RouteLocation>;
const routerGoMock = vitest.fn();

vitest.mock('vue-router', () => ({
  useRoute: () => route,
  useRouter: () => ({ go: routerGoMock }),
}));

const pqrsSample = { id: 'ABC' };

describe('Component Tests', () => {
  let alertService: AlertService;

  afterEach(() => {
    vitest.resetAllMocks();
  });

  describe('Pqrs Management Detail Component', () => {
    let pqrsServiceStub: SinonStubbedInstance<PqrsService>;
    let mountOptions: MountingOptions<PqrsDetailsComponentType>['global'];

    beforeEach(() => {
      route = { params: {} };
      pqrsServiceStub = sinon.createStubInstance<PqrsService>(PqrsService);

      alertService = new AlertService({
        i18n: { t: vitest.fn() } as any,
        bvToast: {
          toast: vitest.fn(),
        } as any,
      });

      mountOptions = {
        stubs: {
          'font-awesome-icon': true,
        },
        provide: {
          alertService,
          pqrsService: () => pqrsServiceStub,
        },
      };
    });

    describe('Navigate to details', () => {
      it('Should call load all on init', async () => {
        // GIVEN
        pqrsServiceStub.find.resolves(pqrsSample);
        route = {
          params: {
            pqrsId: '' + 'ABC',
          },
        };
        const wrapper = shallowMount(PqrsDetails, { global: mountOptions });
        const comp = wrapper.vm;
        // WHEN
        await comp.$nextTick();

        // THEN
        expect(comp.pqrs).toMatchObject(pqrsSample);
      });
    });

    describe('Office suggestions', () => {
      beforeEach(() => {
        route = { params: { pqrsId: pqrsSample.id } };
        pqrsServiceStub.find.resolves({ ...pqrsSample });
      });

      it('assigns only the option explicitly selected by the operator', async () => {
        const offices = [
          { officeId: 'first', officeName: 'Registro', probability: 0.5 },
          { officeId: 'second', officeName: 'Admisiones', probability: 0.3 },
          { officeId: 'third', officeName: 'Archivo', probability: 0.1 },
        ];
        pqrsServiceStub.askOffice.resolves({ offices, requiresReview: true, modelVersion: 'test-model' });
        pqrsServiceStub.assignOffice.resolves({
          data: { ...pqrsSample, oficinaResponder: { id: 'second', nombre: 'Admisiones' } },
          status: 200,
          statusText: 'OK',
          headers: {},
          config: { headers: new AxiosHeaders() },
        });
        const { vm } = shallowMount(PqrsDetails, { global: mountOptions });
        await flushPromises();

        await vm.askOffice();
        expect(vm.officeSuggestions?.offices).toEqual(offices);
        await vm.assignSuggestedOffice();
        expect(pqrsServiceStub.assignOffice.called).toBe(false);

        vm.selectedOfficeId = 'second';
        await vm.assignSuggestedOffice();
        expect(pqrsServiceStub.assignOffice.calledOnceWithExactly(pqrsSample.id, 'second')).toBe(true);
        expect(vm.pqrs?.oficinaResponder?.id).toBe('second');
        expect(vm.isAskOfficeModalVisible).toBe(false);
      });

      it('keeps the selected office and case unchanged when assignment fails', async () => {
        pqrsServiceStub.askOffice.resolves({
          offices: [{ officeId: 'first', officeName: 'Registro', probability: 0.8 }],
          requiresReview: false,
          modelVersion: 'test-model',
        });
        pqrsServiceStub.assignOffice.rejects(new Error('assignment failed'));
        const { vm } = shallowMount(PqrsDetails, { global: mountOptions });
        await flushPromises();

        await vm.askOffice();
        vm.selectedOfficeId = 'first';
        await vm.assignSuggestedOffice();

        expect(vm.officeAssignmentError).toBe(true);
        expect(vm.isAssigningOffice).toBe(false);
        expect(vm.isAskOfficeModalVisible).toBe(true);
        expect(vm.selectedOfficeId).toBe('first');
        expect(vm.pqrs?.oficinaResponder).toBeUndefined();
      });

      it('clears the previous options when the model becomes unavailable', async () => {
        pqrsServiceStub.askOffice.onFirstCall().resolves({
          offices: [{ officeId: 'first', officeName: 'Registro', probability: 0.8 }],
          requiresReview: false,
          modelVersion: 'test-model',
        });
        pqrsServiceStub.askOffice.onSecondCall().rejects(new Error('unavailable'));
        const { vm } = shallowMount(PqrsDetails, { global: mountOptions });
        await flushPromises();

        await vm.askOffice();
        vm.selectedOfficeId = 'first';
        await vm.askOffice();

        expect(vm.officeSuggestionError).toBe(true);
        expect(vm.selectedOfficeId).toBe('');
        expect(vm.officeSuggestions).toBeNull();
        await vm.assignSuggestedOffice();
        expect(pqrsServiceStub.assignOffice.called).toBe(false);
      });
    });

    describe('Previous state', () => {
      it('Should go previous state', async () => {
        pqrsServiceStub.find.resolves(pqrsSample);
        const wrapper = shallowMount(PqrsDetails, { global: mountOptions });
        const comp = wrapper.vm;
        await comp.$nextTick();

        comp.previousState();
        await comp.$nextTick();

        expect(routerGoMock).toHaveBeenCalledWith(-1);
      });
    });
  });
});
