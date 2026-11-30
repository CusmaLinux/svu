import axios from 'axios';

import buildPaginationQueryOpts from '@/shared/sort/sorts';

import { type IPqrs } from '@/shared/model/pqrs.model';

const baseApiUrl = 'api/pqrs';

const publicApiUrl = 'api/public/pqrs';

export default class PqrsService {
  public find(id: string | string[]): Promise<IPqrs> {
    return new Promise<IPqrs>((resolve, reject) => {
      axios
        .get(`${baseApiUrl}/${id}`)
        .then(res => {
          resolve(res.data);
        })
        .catch(err => {
          reject(err);
        });
    });
  }

  public requestAccessRecovery(fileNumber: string, email: string, headers?: any): Promise<void> {
    return axios.post(`${publicApiUrl}/access-recovery`, { fileNumber, email }, { headers });
  }

  public async assistedAccessRecovery(id: string): Promise<{ accessToken: string }> {
    const response = await axios.post(`${baseApiUrl}/${id}/access-recovery/assisted`, { institutionalVerificationCompleted: true });
    return response.data;
  }

  public async completeAccessRecovery(challenge: string): Promise<{ accessToken: string | null }> {
    const response = await axios.post(`${publicApiUrl}/access-recovery/complete`, { challenge });
    return response.data;
  }

  public findPublicByAccessToken(accessToken: string): Promise<IPqrs> {
    return new Promise<IPqrs>((resolve, reject) => {
      axios
        .get(`${publicApiUrl}/access`, { headers: { 'X-Citizen-Access-Token': accessToken } })
        .then(res => {
          resolve(res.data);
        })
        .catch(err => {
          reject(err);
        });
    });
  }

  public submitPublicResponse(accessToken: string, formData: FormData, headers?: any): Promise<IPqrs> {
    return new Promise<IPqrs>((resolve, reject) => {
      axios
        .post(`${publicApiUrl}/responses`, formData, { headers: { ...headers, 'X-Citizen-Access-Token': accessToken } })
        .then(res => {
          resolve(res.data);
        })
        .catch(err => {
          reject(err);
        });
    });
  }

  public retrieve(paginationQuery?: any): Promise<any> {
    return new Promise<any>((resolve, reject) => {
      axios
        .get(`${baseApiUrl}?${buildPaginationQueryOpts(paginationQuery)}`)
        .then(res => {
          resolve(res);
        })
        .catch(err => {
          reject(err);
        });
    });
  }

  public askOffice(id: string): Promise<any> {
    return new Promise<any>((resolve, reject) => {
      axios
        .get(`${baseApiUrl}/${id}/suggest-office`)
        .then(res => {
          resolve(res);
        })
        .catch(err => {
          reject(err);
        });
    });
  }

  public assignOffice(id: string, officeName: string): Promise<any> {
    return new Promise<any>((resolve, reject) => {
      axios
        .put(`${baseApiUrl}/${id}/office`, null, { params: { officeName: officeName } })
        .then(res => {
          resolve(res);
        })
        .catch(err => {
          reject(err);
        });
    });
  }

  public search(paginationQuery: any, query?: string): Promise<any> {
    let queryOpts = buildPaginationQueryOpts(paginationQuery);

    if (query && query.trim() !== '') {
      queryOpts += `&query=${encodeURIComponent(query)}`;
    }

    return axios.get(`${baseApiUrl}/search?${queryOpts}`);
  }

  public delete(id: string): Promise<any> {
    return new Promise<any>((resolve, reject) => {
      axios
        .delete(`${baseApiUrl}/${id}`)
        .then(res => {
          resolve(res);
        })
        .catch(err => {
          reject(err);
        });
    });
  }

  public create(entity: IPqrs): Promise<IPqrs> {
    return new Promise<IPqrs>((resolve, reject) => {
      axios
        .post(`${baseApiUrl}`, entity)
        .then(res => {
          resolve(res.data);
        })
        .catch(err => {
          reject(err);
        });
    });
  }

  public submitPqrsRequest(formData: FormData, headers?: any): Promise<IPqrs> {
    return new Promise<IPqrs>((resolve, reject) => {
      axios
        .post(`${publicApiUrl}`, formData, { headers })
        .then(res => {
          resolve(res.data);
        })
        .catch(err => {
          reject(err);
        });
    });
  }

  public submitPqrsMultipart(entity: IPqrs, files: File[], requestKey: string, headers?: any): Promise<IPqrs> {
    const formData = new FormData();
    const request = { ...entity, _transientAttachments: [] };
    formData.append('pqrs', new Blob([JSON.stringify(request)], { type: 'application/json' }));
    files.forEach(file => formData.append('files', file));
    return axios.post(`${publicApiUrl}`, formData, { headers: { ...headers, 'Idempotency-Key': requestKey } }).then(res => res.data);
  }

  public update(entity: IPqrs): Promise<IPqrs> {
    return new Promise<IPqrs>((resolve, reject) => {
      axios
        .put(`${baseApiUrl}/${entity.id}`, entity)
        .then(res => {
          resolve(res.data);
        })
        .catch(err => {
          reject(err);
        });
    });
  }

  public partialUpdate(entity: IPqrs): Promise<IPqrs> {
    return new Promise<IPqrs>((resolve, reject) => {
      axios
        .patch(`${baseApiUrl}/${entity.id}`, entity)
        .then(res => {
          resolve(res.data);
        })
        .catch(err => {
          reject(err);
        });
    });
  }

  public submitSatisfactionSurvey(accessToken: string, survey: any): Promise<any> {
    return new Promise<any>((resolve, reject) => {
      axios
        .post(`${publicApiUrl}/survey`, survey, { headers: { 'X-Citizen-Access-Token': accessToken } })
        .then(res => {
          resolve(res.data);
        })
        .catch(err => {
          reject(err);
        });
    });
  }
}
