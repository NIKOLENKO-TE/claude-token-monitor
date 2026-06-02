/**
 * Cloudflare Worker — Claude Token Monitor donor verification
 *
 * Env secrets (set via `wrangler secret put BMC_TOKEN`):
 *   BMC_TOKEN  — your Buy Me a Coffee API token
 *               (buymeacoffee.com → Dashboard → Extras → API)
 *
 * Deploy:
 *   npm install -g wrangler
 *   wrangler login
 *   wrangler secret put BMC_TOKEN
 *   wrangler deploy
 *
 * Usage: GET /verify?username=NightHawkX
 *        → { "verified": true | false }
 */

export default {
  async fetch(request, env) {
    const corsHeaders = {
      'Access-Control-Allow-Origin': '*',
      'Content-Type': 'application/json',
    };

    if (request.method === 'OPTIONS') {
      return new Response(null, { status: 204, headers: corsHeaders });
    }

    if (request.method !== 'GET') {
      return new Response(JSON.stringify({ error: 'method not allowed' }), {
        status: 405, headers: corsHeaders,
      });
    }

    const url = new URL(request.url);
    const username = url.searchParams.get('username')?.trim();

    if (!username) {
      return new Response(JSON.stringify({ verified: false, error: 'username required' }), {
        status: 400, headers: corsHeaders,
      });
    }

    if (!env.BMC_TOKEN) {
      return new Response(JSON.stringify({ verified: false, error: 'server misconfigured' }), {
        status: 500, headers: corsHeaders,
      });
    }

    try {
      let page = 1;
      while (page <= 20) { // safety cap: max 500 supporters
        const resp = await fetch(
          `https://developers.buymeacoffee.com/api/v1/supporters?page=${page}`,
          { headers: { Authorization: `Bearer ${env.BMC_TOKEN}` } }
        );

        if (!resp.ok) {
          return new Response(
            JSON.stringify({ verified: false, error: `bmc_${resp.status}` }),
            { status: 502, headers: corsHeaders }
          );
        }

        const data = await resp.json();
        const supporters = data.data ?? [];

        const found = supporters.some(
          (s) => s.supporter_name?.toLowerCase() === username.toLowerCase()
        );
        if (found) {
          return new Response(JSON.stringify({ verified: true }), { headers: corsHeaders });
        }

        if (!data.next_page_url || supporters.length === 0) break;
        page++;
      }

      return new Response(JSON.stringify({ verified: false }), { headers: corsHeaders });
    } catch (e) {
      return new Response(
        JSON.stringify({ verified: false, error: 'internal error' }),
        { status: 500, headers: corsHeaders }
      );
    }
  },
};
