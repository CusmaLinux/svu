/* tslint:disable max-line-length */
import axios from 'axios';
import sinon from 'sinon';
import dayjs from 'dayjs';

import PqrsService from './pqrs.service';
import { DATE_TIME_FORMAT } from '@/shared/composables/date-format';
import { Pqrs } from '@/shared/model/pqrs.model';

const error = {
  response: {
    status: null,
    data: {
      type: null,
    },
  },
};

const axiosStub = {
  get: sinon.stub(axios, 'get'),
  post: sinon.stub(axios, 'post'),
  put: sinon.stub(axios, 'put'),
  patch: sinon.stub(axios, 'patch'),
  delete: sinon.stub(axios, 'delete'),
};

describe('Service Tests', () => {
  describe('Pqrs Service', () => {
    let service: PqrsService;
    let elemDefault;
    let currentDate: Date;

    beforeEach(() => {
      service = new PqrsService();
      currentDate = new Date();
      elemDefault = new Pqrs('ABC', 'AAAAAAA', 'AAAAAAA', currentDate, currentDate, 'AAAAAAA');
    });

    describe('Service methods', () => {
      it('requests recovery with both the case number and associated email', async () => {
        axiosStub.post.resetHistory();
        axiosStub.post.resolves({ data: undefined });
        const headers = { 'X-Recaptcha-Token': 'synthetic-recaptcha' };

        await service.requestAccessRecovery('SYNTHETIC-123', 'citizen@example.invalid', headers);

        sinon.assert.calledOnceWithExactly(
          axiosStub.post,
          'api/public/pqrs/access-recovery',
          { fileNumber: 'SYNTHETIC-123', email: 'citizen@example.invalid' },
          { headers },
        );
      });

      it('sends citizen access tokens in a header, never in the request path', async () => {
        axiosStub.get.resetHistory();
        axiosStub.get.resolves({ data: {} });
        const token = 'synthetic-citizen-token';

        await service.findPublicByAccessToken(token);

        sinon.assert.calledOnceWithExactly(axiosStub.get, 'api/public/pqrs/access', {
          headers: { 'X-Citizen-Access-Token': token },
        });
      });

      it('returns the ranked office suggestions from the response body', async () => {
        axiosStub.get.resetHistory();
        const result = {
          offices: [{ officeId: 'office-1', officeName: 'Registro', probability: 0.8 }],
          requiresReview: false,
          modelVersion: 'test-model',
        };
        axiosStub.get.resolves({ data: result });

        await expect(service.askOffice('ABC')).resolves.toEqual(result);
        sinon.assert.calledOnceWithExactly(axiosStub.get, 'api/pqrs/ABC/suggest-office');
      });

      it('assigns the selected office by ID', async () => {
        axiosStub.put.resetHistory();
        const response = { data: { id: 'ABC', oficinaResponder: { id: 'office-2' } } };
        axiosStub.put.resolves(response);

        await expect(service.assignOffice('ABC', 'office-2')).resolves.toEqual(response);
        sinon.assert.calledOnceWithExactly(axiosStub.put, 'api/pqrs/ABC/office', null, { params: { officeId: 'office-2' } });
      });

      it('should find an element', async () => {
        const returnedFromService = {
          fechaCreacion: dayjs(currentDate).format(DATE_TIME_FORMAT),
          fechaLimiteRespuesta: dayjs(currentDate).format(DATE_TIME_FORMAT),
          ...elemDefault,
        };
        axiosStub.get.resolves({ data: returnedFromService });

        return service.find('ABC').then(res => {
          expect(res).toMatchObject(elemDefault);
        });
      });

      it('should not find an element', async () => {
        axiosStub.get.rejects(error);
        return service
          .find('ABC')
          .then()
          .catch(err => {
            expect(err).toMatchObject(error);
          });
      });

      it('should create a Pqrs', async () => {
        const returnedFromService = {
          id: 'ABC',
          fechaCreacion: dayjs(currentDate).format(DATE_TIME_FORMAT),
          fechaLimiteRespuesta: dayjs(currentDate).format(DATE_TIME_FORMAT),
          ...elemDefault,
        };
        const expected = { fechaCreacion: currentDate, fechaLimiteRespuesta: currentDate, ...returnedFromService };

        axiosStub.post.resolves({ data: returnedFromService });
        return service.create({}).then(res => {
          expect(res).toMatchObject(expected);
        });
      });

      it('should not create a Pqrs', async () => {
        axiosStub.post.rejects(error);

        return service
          .create({})
          .then()
          .catch(err => {
            expect(err).toMatchObject(error);
          });
      });

      it('should update a Pqrs', async () => {
        const returnedFromService = {
          titulo: 'BBBBBB',
          descripcion: 'BBBBBB',
          fechaCreacion: dayjs(currentDate).format(DATE_TIME_FORMAT),
          fechaLimiteRespuesta: dayjs(currentDate).format(DATE_TIME_FORMAT),
          estado: 'BBBBBB',
          ...elemDefault,
        };

        const expected = { fechaCreacion: currentDate, fechaLimiteRespuesta: currentDate, ...returnedFromService };
        axiosStub.put.resolves({ data: returnedFromService });

        return service.update(expected).then(res => {
          expect(res).toMatchObject(expected);
        });
      });

      it('should not update a Pqrs', async () => {
        axiosStub.put.rejects(error);

        return service
          .update({})
          .then()
          .catch(err => {
            expect(err).toMatchObject(error);
          });
      });

      it('should partial update a Pqrs', async () => {
        const patchObject = {
          titulo: 'BBBBBB',
          descripcion: 'BBBBBB',
          fechaLimiteRespuesta: dayjs(currentDate).format(DATE_TIME_FORMAT),
          estado: 'BBBBBB',
          ...new Pqrs(),
        };
        const returnedFromService = Object.assign(patchObject, elemDefault);

        const expected = { fechaCreacion: currentDate, fechaLimiteRespuesta: currentDate, ...returnedFromService };
        axiosStub.patch.resolves({ data: returnedFromService });

        return service.partialUpdate(patchObject).then(res => {
          expect(res).toMatchObject(expected);
        });
      });

      it('should not partial update a Pqrs', async () => {
        axiosStub.patch.rejects(error);

        return service
          .partialUpdate({})
          .then()
          .catch(err => {
            expect(err).toMatchObject(error);
          });
      });

      it('should return a list of Pqrs', async () => {
        const returnedFromService = {
          titulo: 'BBBBBB',
          descripcion: 'BBBBBB',
          fechaCreacion: dayjs(currentDate).format(DATE_TIME_FORMAT),
          fechaLimiteRespuesta: dayjs(currentDate).format(DATE_TIME_FORMAT),
          estado: 'BBBBBB',
          ...elemDefault,
        };
        const expected = { fechaCreacion: currentDate, fechaLimiteRespuesta: currentDate, ...returnedFromService };
        axiosStub.get.resolves([returnedFromService]);
        return service.retrieve({ sort: {}, page: 0, size: 10 }).then(res => {
          expect(res).toContainEqual(expected);
        });
      });

      it('should not return a list of Pqrs', async () => {
        axiosStub.get.rejects(error);

        return service
          .retrieve()
          .then()
          .catch(err => {
            expect(err).toMatchObject(error);
          });
      });

      it('should delete a Pqrs', async () => {
        axiosStub.delete.resolves({ ok: true });
        return service.delete('ABC').then(res => {
          expect(res.ok).toBeTruthy();
        });
      });

      it('should not delete a Pqrs', async () => {
        axiosStub.delete.rejects(error);

        return service
          .delete('ABC')
          .then()
          .catch(err => {
            expect(err).toMatchObject(error);
          });
      });
    });
  });
});
