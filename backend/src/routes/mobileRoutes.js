import { Router } from 'express';
import {
  importTransactions,
  getSyncStatus,
  getSettings,
  updateSettings,
  disconnectDevice,
} from '../controllers/mobileController.js';
import { requireAuth, requireActiveMobileToken } from '../middleware/auth.js';

const router = Router();

// Protect all mobile integration endpoints with user authentication + revocation check
router.use(requireAuth);
router.use(requireActiveMobileToken);

router.post('/transactions/import', importTransactions);
router.get('/sync/status', getSyncStatus);
router.get('/settings', getSettings);
router.put('/settings', updateSettings);
router.delete('/disconnect', disconnectDevice);

export default router;
