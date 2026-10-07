#!/usr/bin/env python3
"""
Checks the billing webhook the way an attacker would.

This endpoint is public, because the caller is Stripe and not a signed-in user.
The signature is therefore the only thing between an attacker and a forged
"payment succeeded", which makes it the most security-critical route in the
application - so it gets its own test rather than a line in a bigger script.

Run it against an instance started with STRIPE_SECRET_KEY and
STRIPE_WEBHOOK_SECRET set, then pass the same webhook secret here:

    ./verify-webhook-security.py --secret whsec_... --api http://localhost:8080

Every case must print PASS. One FAIL means somebody can buy Premium for free.
"""
import argparse
import hashlib
import hmac
import json
import time
import urllib.error
import urllib.request
import uuid

# The demo patient from the seed data (V900__seed_demo_data.sql).
DEMO_PATIENT_ID = "d0000000-0000-4000-a000-000000000004"

failures = []


def post(api, body, signature_header):
    """Posts a raw body and returns (status, response text)."""
    headers = {"Content-Type": "application/json"}
    if signature_header is not None:
        headers["Stripe-Signature"] = signature_header
    request = urllib.request.Request(
        api + "/api/billing/webhook", data=body.encode(), headers=headers)
    try:
        with urllib.request.urlopen(request) as response:
            return response.status, response.read().decode()
    except urllib.error.HTTPError as error:
        return error.code, error.read().decode()


def check(label, expected_status, actual_status, note=""):
    ok = expected_status == actual_status
    if not ok:
        failures.append(label)
    print(f"  [{'PASS' if ok else 'FAIL'}] {label:<44} "
          f"expected {expected_status}, got {actual_status} {note}")


def sign(secret, timestamp, body):
    """Builds a Stripe-Signature header exactly the way Stripe does.

    The signed value is "<timestamp>.<raw body>" - the timestamp is inside the
    HMAC, which is what makes a captured request useless once it is older than
    the tolerance.
    """
    signed_payload = f"{timestamp}.{body}".encode()
    digest = hmac.new(secret.encode(), signed_payload, hashlib.sha256).hexdigest()
    return f"t={timestamp},v1={digest}"


def subscription_event(plan_code="PREMIUM", user_id=DEMO_PATIENT_ID):
    """A minimal but realistic customer.subscription.updated event."""
    now = int(time.time())
    return {
        "id": "evt_" + uuid.uuid4().hex[:20],
        "object": "event",
        "type": "customer.subscription.updated",
        "created": now,
        "data": {"object": {
            "id": "sub_" + uuid.uuid4().hex[:14],
            "object": "subscription",
            "customer": "cus_" + uuid.uuid4().hex[:14],
            "status": "active",
            "cancel_at_period_end": False,
            "current_period_start": now,
            "current_period_end": now + 30 * 24 * 3600,
            "metadata": {
                "mindspace_user_id": user_id,
                "mindspace_plan_code": plan_code,
            },
            "items": {"object": "list", "data": []},
        }},
    }


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--api", default="http://localhost:8080")
    parser.add_argument("--secret", required=True,
                        help="the same STRIPE_WEBHOOK_SECRET the server was started with")
    args = parser.parse_args()

    now = int(time.time())
    body = json.dumps(subscription_event())

    print("Requests that must be refused (400 - and Stripe must not retry them):")

    status, _ = post(args.api, body, None)
    check("no signature header at all", 400, status)

    status, _ = post(args.api, body, "")
    check("empty signature header", 400, status)

    status, _ = post(args.api, body, "garbage")
    check("unparseable signature header", 400, status)

    status, _ = post(args.api, body, f"t={now},v1=deadbeef")
    check("short forged signature", 400, status)

    status, _ = post(args.api, body, f"t={now},v1={'ab' * 32}")
    check("full-length forged signature", 400, status)

    # A real signature over a *different* body. This is the attack that catches
    # implementations which verify the header in isolation.
    other = sign(args.secret, now, json.dumps(subscription_event()))
    status, _ = post(args.api, body, other)
    check("valid signature, swapped body", 400, status)

    # A real signature that is simply too old. Guards replay.
    stale = sign(args.secret, now - 3600, body)
    status, _ = post(args.api, body, stale)
    check("correct signature, one hour old", 400, status)

    # Correct signature, one character of the digest flipped.
    good = sign(args.secret, now, body)
    flipped = good[:-1] + ("0" if good[-1] != "0" else "1")
    status, _ = post(args.api, body, flipped)
    check("one character of the digest changed", 400, status)

    # Not valid JSON. This one used to answer 200, because the Stripe SDK
    # parses the body before it verifies the signature, so the parse failure
    # escaped as an unexpected error and the catch-all replied "received".
    status, _ = post(args.api, "this is not json", f"t={now},v1=deadbeef")
    check("junk body with a forged signature", 400, status)

    print("\nRequests that must be accepted:")

    status, text = post(args.api, body, good)
    check("correctly signed event", 200, status, text)

    # Replaying a delivery Stripe already sent must be a no-op, not a second
    # subscription. Stripe retries on any timeout, so this happens for real.
    status, text = post(args.api, body, good)
    check("the same delivery replayed", 200, status, text)

    print()
    if failures:
        print(f"{len(failures)} CHECK(S) FAILED: " + ", ".join(failures))
        raise SystemExit(1)
    print("All webhook checks passed.")


if __name__ == "__main__":
    main()
