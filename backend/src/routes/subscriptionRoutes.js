import { Router } from 'express';
import {
  getSubscriptions,
  createSubscription,
  updateSubscription,
  deleteSubscription,
  syncSubscriptions,
} from '../controllers/subscriptionController.js';
import { requireDatabase } from '../config/database.js';
import { requireAuth } from '../middleware/auth.js';

const router = Router();
router.use(requireDatabase);
router.use(requireAuth);

router.get('/', getSubscriptions);
router.post('/', createSubscription);
router.post('/sync', syncSubscriptions);
router.put('/:id', updateSubscription);
router.delete('/:id', deleteSubscription);

export default router;
