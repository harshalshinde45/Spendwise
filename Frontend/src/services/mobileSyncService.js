import { apiRequest } from './api';

export const mobileSyncService = {
  /**
   * Fetch connected Android companion device status and recent imports.
   */
  async getSyncStatus() {
    return apiRequest('/mobile/sync/status');
  },

  /**
   * Update mobile companion settings.
   */
  async updateSettings(data) {
    return apiRequest('/mobile/settings', {
      method: 'PUT',
      body: data,
    });
  },

  /**
   * Disconnect the paired companion device.
   */
  async disconnectDevice() {
    return apiRequest('/mobile/disconnect', {
      method: 'DELETE',
    });
  },
};
