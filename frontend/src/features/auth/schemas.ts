import { z } from "zod";

export const registerSchema = z.object({
  username: z.string().regex(/^[a-zA-Z0-9][a-zA-Z0-9-]{1,38}$/, "2-39 letters, digits or hyphens"),
  email: z.email("Enter a valid email address"),
  password: z.string().min(10, "Use at least 10 characters").max(72, "Use at most 72 characters"),
});
export const loginSchema = z.object({ login: z.string().min(1, "Required"), password: z.string().min(1, "Required") });
export const repositorySchema = z.object({
  name: z.string().regex(/^(?!\.)(?!.*\.git$)[A-Za-z0-9._-]{1,100}$/, "Letters, digits, . _ - only; must not end in .git"),
  description: z.string().max(350),
  isPrivate: z.boolean(),
  initReadme: z.boolean(),
});
