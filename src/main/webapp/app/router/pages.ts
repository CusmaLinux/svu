const PublicPqrsDetails = () => import('@/entities/pqrs/api/public-pqrs-details.vue');
const PublicPqrsNew = () => import('@/entities/pqrs/api/public-pqrs-create.vue');
const PublicPqrsVerify = () => import('@/entities/pqrs/api/public-pqrs-verify.vue');
const ConsultRequirement = () => import('@/pages/consult-requirement/consult-requirement.vue');
const PublicPqrsRecover = () => import('@/pages/public-pqrs-recover/public-pqrs-recover.vue');

export default [
  {
    path: '/public/pqrs/new',
    name: 'PublicPqrsNew',
    component: PublicPqrsNew,
  },
  {
    path: '/public/pqrs/track/:accessToken',
    name: 'PublicPqrsDetails',
    component: PublicPqrsDetails,
    props: true,
  },
  {
    path: '/public/pqrs/track',
    name: 'PublicPqrsTrackFromLink',
    component: PublicPqrsDetails,
  },
  {
    path: '/public/pqrs/recover',
    name: 'PublicPqrsRecover',
    component: PublicPqrsRecover,
  },

  {
    path: '/public/pqrs/verify',
    name: 'PublicPqrsVerify',
    component: PublicPqrsVerify,
  },

  {
    path: '/public/pqrs/consult',
    name: 'ConsultRequirement',
    component: ConsultRequirement,
  },
];
