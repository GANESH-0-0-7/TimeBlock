import type { NextConfig } from "next";

/**
 * This Next.js app is only the hosted preview of the TimeBlock web client. The product is the Java
 * backend in backend/ and the React app in frontend/ (compiled into public/ by `build:preview`).
 */
const gateway = process.env.TIMEBLOCK_GATEWAY_URL;

const nextConfig: NextConfig = {
  async rewrites() {
    return {
      beforeFiles: [],
      afterFiles: gateway ? [{ source: "/api/v1/:path*", destination: `${gateway}/api/v1/:path*` }] : [],
      // Client-side routes all resolve to the single-page app.
      fallback: [
        { source: "/", destination: "/index.html" },
        { source: "/:path((?!api/).*)", destination: "/index.html" },
      ],
    };
  },
};

export default nextConfig;
