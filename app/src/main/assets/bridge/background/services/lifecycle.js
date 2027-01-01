export const createLifecycle = ({ emit, session, credentials, dealer, presence, query }) => {
  const publishSession = async () => {
    const signedIn = await session.isSignedIn();
    emit("session", { signedIn });
    if (signedIn) void dealer.connect();
    else dealer.close();
  };

  const verifyToken = async () => {
    try {
      await query("profileAttributes", {});
    } catch (error) {
      console.warn("watch", error);
    }
  };

  const rest = () => {
    if (presence.idle(dealer.cluster)) dealer.rest();
  };

  const watch = async ({ on }) => {
    presence.watched = on;
    if (!on) return rest();
    if (dealer.connected) return dealer.replay();
    if (credentials.bearer && (await session.isSignedIn())) {
      dealer.resetBackoff();
      await verifyToken();
      await dealer.connect();
    }
  };

  const sounding = async ({ on }) => {
    presence.sounding = on;
    if (on) await dealer.connect();
    else rest();
  };

  const refresh = async () => {
    await publishSession();
    await dealer.replay();
  };

  return { publishSession, handlers: { watch, sounding, refresh } };
};
