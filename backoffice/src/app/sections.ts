import type { ComponentType } from 'react';
import { Equipment } from '../features/equipment/Equipment';
import { ManagerRequests } from '../features/requests/ManagerRequests';
import { PreventivePlans } from '../features/preventive/PreventivePlans';
import { Requests } from '../features/requests/Requests';
import { WorkOrders } from '../features/work-orders/WorkOrders';
import {
  AccountChanged, ApiError, listInterventionRequests, listMyInterventionRequests, passwordChangeRequired, unauthorized,
  type Session,
} from '../shared/api';
import type { SectionProps } from '../shared/section';
import type { IconName } from '../shared/ui';
import { fr } from './fr';

type Access = (session: Session, keep: (renewed: Session) => void) => Promise<unknown>;

// The session does not carry the roles, so the server is asked: a read reserved for the role of the section.
const requester: Access = listMyInterventionRequests;
const manager: Access = (session, keep) => listInterventionRequests(session, keep, 'SUBMITTED');

export type Section = {
  id: string;
  icon: IconName;
  label: string;
  access?: Access;
  Page: ComponentType<SectionProps>;
};

export const sections: Section[] = [
  { id: 'equipment', icon: 'machine', label: fr.equipment, Page: Equipment },
  { id: 'requests', icon: 'request', label: fr.requests, access: requester, Page: Requests },
  { id: 'decisions', icon: 'check', label: fr.managerRequests, access: manager, Page: ManagerRequests },
  { id: 'workOrders', icon: 'jobs', label: fr.workOrders, access: manager, Page: WorkOrders },
  { id: 'plans', icon: 'calendar', label: fr.plans, access: manager, Page: PreventivePlans },
];

// Only a refusal of the role hides a section: after an outage its page explains the failure and offers a retry.
export async function allowedSections(session: Session, keep: (renewed: Session) => void) {
  let current = session;
  const refused = new Set<Access>();
  for (const access of new Set(sections.flatMap((section) => section.access ?? []))) {
    try {
      await access(current, (renewed) => {
        current = renewed;
        keep(renewed);
      });
    } catch (failure) {
      if (failure instanceof AccountChanged || unauthorized(failure) || passwordChangeRequired(failure)) throw failure;
      if (failure instanceof ApiError && failure.code === 'ACCESS_DENIED') refused.add(access);
    }
  }
  return sections.filter((section) => !section.access || !refused.has(section.access));
}
