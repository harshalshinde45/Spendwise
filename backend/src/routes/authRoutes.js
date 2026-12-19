import { Router } from 'express';
import {
  register,
  login,
  getMe,
  refreshSession,
  logout,
  forgotPassword,
  resetPassword,
} from '../controllers/authController.js';
import { requireAuth } from '../middleware/auth.js';
import { requireDatabase } from '../config/database.js';

const router = Router();

// Apply requireDatabase to ensure MongoDB connection is operational
router.use(requireDatabase);

router.post('/register', register);
router.post('/login', login);
router.post('/refresh', refreshSession);
router.post('/logout', logout);
router.post('/forgot-password', forgotPassword);
router.post('/reset-password', resetPassword);
router.get('/me', requireAuth, getMe);

export default router;
