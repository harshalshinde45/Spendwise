import { Router } from 'express';
import { exportUserData, getUserAuditLog } from '../controllers/privacyController.js';
import { requireDatabase } from '../config/database.js';
import { requireAuth } from '../middleware/auth.js';

const router = Router();
router.use(requireDatabase);
router.use(requireAuth);

router.get('/export', exportUserData);
router.get('/audit-log', getUserAuditLog);

export default router;
