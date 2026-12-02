import sys
p = "app/src/main/java/com/yusufmawj/app/MainActivity.java"
s = open(p, encoding="utf-8").read()

def rep(old, new):
    global s
    if s.count(old) != 1:
        print("PATCHFAIL count=%d for %r" % (s.count(old), old[:70])); sys.exit(1)
    s = s.replace(old, new)

# --- Vid keeps the channel url
rep(r'''        String chan; // subscribed channel this item came from (feed only)''',
    r'''        String chan; // subscribed channel this item came from (feed only)
        String chUrl; // canonical channel url (uploader), used to open the channel profile''')
rep(r'''            v.uploader = it.getUploaderName();
            v.when = it.getTextualUploadDate();''', r'''            v.uploader = it.getUploaderName();
            v.chUrl = it.getUploaderUrl();
            v.when = it.getTextualUploadDate();''')
rep(r'''            v.uploader = it.getUploaderName();
            v.dur = it.getDuration();''', r'''            v.uploader = it.getUploaderName();
            v.chUrl = it.getUploaderUrl();
            v.dur = it.getDuration();''')
rep(r'''            o.put("up", uploader == null ? "" : uploader);''', r'''            o.put("up", uploader == null ? "" : uploader);
            o.put("upu", chUrl == null ? "" : chUrl);''')
rep(r'''            v.uploader = o.optString("up");''', r'''            v.uploader = o.optString("up");
            v.chUrl = o.optString("upu").isEmpty() ? null : o.optString("upu");''')
rep(r'''                        x.chan = sub[1];''', r'''                        x.chan = sub[1];
                        x.chUrl = sub[0];''')

# --- subscriptions compare by channel id
rep(r'''    private boolean isSubscribed(String url) {
        for (String[] s : subs) if (s[0].equals(url)) return true;
        return false;
    }''', r'''    static String cid(String u) {
        if (u == null) return "";
        int i = u.indexOf("/channel/");
        if (i < 0) return u;
        String r = u.substring(i + 9);
        int e = 0;
        while (e < r.length() && "/?#".indexOf(r.charAt(e)) < 0) e++;
        return r.substring(0, e);
    }

    private boolean isSubscribed(String url) {
        for (String[] s : subs) if (s[0].equals(url) || cid(s[0]).equals(cid(url))) return true;
        return false;
    }

    private void removeSubUrl(String url) {
        java.util.Iterator<String[]> itr = subs.iterator();
        while (itr.hasNext()) {
            String[] x = itr.next();
            if (x[0].equals(url) || cid(x[0]).equals(cid(url))) itr.remove();
        }
        saveSubs();
        if (mode == 2) showSubs();
    }''')

# --- subscriptions row opens the profile
rep(r'''                openChannel(subs.get(pos)[0], subs.get(pos)[1]);
            } else if (mode == 3) {''', r'''                openChannelProfile(subs.get(pos)[0], subs.get(pos)[1]);
            } else if (mode == 3) {''')

# --- adapter: separate clickable channel name
rep(r'''    private class ResultAdapter extends ArrayAdapter<Vid> {
        ResultAdapter() {
            super(MainActivity.this, 0, items);
        }''', r'''    private class ResultAdapter extends ArrayAdapter<Vid> {
        private boolean plain;

        ResultAdapter() {
            super(MainActivity.this, 0, items);
        }

        ResultAdapter(List<Vid> data) {
            super(MainActivity.this, 0, data);
            plain = true;
        }''')
rep(r'''                col.addView(title);
                col.addView(sub);
                row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
                row.setTag(new Object[]{img, title, sub, badge});''', r'''                TextView up = new TextView(MainActivity.this);
                up.setTextSize(12);
                up.setSingleLine(true);
                up.setEllipsize(android.text.TextUtils.TruncateAt.END);
                up.setMaxWidth(dp(170));
                up.setPadding(0, dp(6), dp(4), dp(6));
                up.setContentDescription("channel link");
                LinearLayout subRow = new LinearLayout(MainActivity.this);
                subRow.setOrientation(LinearLayout.HORIZONTAL);
                subRow.setGravity(Gravity.CENTER_VERTICAL);
                subRow.addView(up);
                subRow.addView(sub);
                col.addView(title);
                col.addView(subRow);
                row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
                row.setTag(new Object[]{img, title, sub, badge, up});''')
rep(r'''            badge = (TextView) h[3];
            Vid it = getItem(pos);
            boolean isNew = mode == 1 &&''', r'''            badge = (TextView) h[3];
            TextView up = (TextView) h[4];
            Vid it = getItem(pos);
            boolean isNew = !plain && mode == 1 &&''')
rep(r'''            sub.setText((it.uploader == null ? "" : it.uploader) + (it.when == null ? "" : "  \u2022  " + it.when));''',
    r'''            final String upName = it.uploader == null ? "" : it.uploader;
            final String chu = it.chUrl;
            up.setText(upName);
            up.setVisibility(upName.isEmpty() ? View.GONE : View.VISIBLE);
            sub.setText(it.when == null ? "" : (upName.isEmpty() ? "" : "  \u2022  ") + it.when);
            boolean link = !plain && chu != null && !chu.isEmpty();
            up.setTextColor(link ? Color.parseColor("#8AB4F8") : Color.LTGRAY);
            up.setPaintFlags(link ? (up.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG) : (up.getPaintFlags() & ~android.graphics.Paint.UNDERLINE_TEXT_FLAG));
            up.setClickable(link);
            up.setOnClickListener(link ? v -> openChannelProfile(chu, upName) : null);''')

# --- player: channel link
rep(r'''    private TextView playerTitle;''', r'''    private TextView playerTitle, playerChan;''')
rep(r'''        box.addView(tb);
        box.addView(actions);''', r'''        playerChan = new TextView(this);
        playerChan.setTextColor(Color.parseColor("#8AB4F8"));
        playerChan.setTextSize(14);
        playerChan.setSingleLine(true);
        playerChan.setEllipsize(android.text.TextUtils.TruncateAt.END);
        playerChan.setPadding(dp(10), dp(8), dp(10), dp(8));
        playerChan.setContentDescription("player channel link");
        playerChan.setOnClickListener(v -> {
            if (current != null) openChannelProfile(current.getUploaderUrl(), current.getUploaderName());
        });
        box.addView(tb);
        box.addView(playerChan);
        box.addView(actions);''')
rep(r'''        current = s;
        refreshToolbar();''', r'''        current = s;
        playerChan.setText(s.getUploaderName() == null || s.getUploaderName().isEmpty() ? "" : "\u2197 " + s.getUploaderName());
        refreshToolbar();''')

# --- the profile screen
rep("    private LinearLayout feedBar;\n", r'''    private android.app.Dialog profileDlg;

    private void loadInto(final ImageView iv, final String u) {
        if (u == null || u.isEmpty()) return;
        iv.setTag(u);
        io.execute(() -> {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(8000);
                InputStream in = c.getInputStream();
                final Bitmap bm = BitmapFactory.decodeStream(in);
                in.close();
                runOnUiThread(() -> {
                    if (bm != null && u.equals(iv.getTag())) {
                        iv.setImageBitmap(bm);
                        iv.setVisibility(View.VISIBLE);
                    }
                });
            } catch (Throwable ignored) {
            }
        });
    }

    /** Opens the channel profile as a full-screen page over the current screen, so the list and scroll position underneath stay as they were. */
    private void openChannelProfile(final String url, final String nameHint) {
        if (url == null || url.isEmpty()) {
            Toast.makeText(this, "Channel not available", Toast.LENGTH_SHORT).show();
            return;
        }
        if (profileDlg != null && profileDlg.isShowing()) return;
        new ProfileScreen(url, nameHint == null ? "" : nameHint);
    }

    private class ProfileScreen {
        final String url;
        final android.app.Dialog dlg;
        final ListView lv;
        final List<Vid> vl = new ArrayList<>();
        final ResultAdapter ad;
        final TextView tName, tSubs, tDesc, tStatus;
        final ImageView banner, avatar;
        final Button bSub, bRetry;
        ChannelInfo ci;
        org.schabi.newpipe.extractor.linkhandler.ListLinkHandler tab;
        org.schabi.newpipe.extractor.Page next;
        boolean busy;

        ProfileScreen(String url, String nameHint) {
            this.url = url;
            dlg = new android.app.Dialog(MainActivity.this, android.R.style.Theme_Material_NoActionBar_Fullscreen);
            LinearLayout rt = new LinearLayout(MainActivity.this);
            rt.setOrientation(LinearLayout.VERTICAL);
            rt.setBackgroundColor(Color.parseColor("#121212"));
            rt.setPadding(0, dp(24), 0, 0);
            LinearLayout bar = new LinearLayout(MainActivity.this);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            bar.setBackgroundColor(Color.parseColor("#E53935"));
            Button back = new Button(MainActivity.this);
            back.setText("\u2190");
            back.setTextColor(Color.WHITE);
            back.setBackgroundColor(Color.TRANSPARENT);
            back.setContentDescription("Back");
            back.setOnClickListener(v -> dlg.dismiss());
            bar.addView(back, new LinearLayout.LayoutParams(dp(56), -2));
            TextView tt = new TextView(MainActivity.this);
            tt.setText("Channel / \u0627\u0644\u0642\u0646\u0627\u0629");
            tt.setTextColor(Color.WHITE);
            tt.setTextSize(16);
            bar.addView(tt);
            rt.addView(bar, new LinearLayout.LayoutParams(-1, dp(48)));

            lv = new ListView(MainActivity.this);
            lv.setDividerHeight(0);
            LinearLayout head = new LinearLayout(MainActivity.this);
            head.setOrientation(LinearLayout.VERTICAL);
            banner = new ImageView(MainActivity.this);
            banner.setScaleType(ImageView.ScaleType.CENTER_CROP);
            banner.setVisibility(View.GONE);
            head.addView(banner, new LinearLayout.LayoutParams(-1, dp(100)));
            LinearLayout who = new LinearLayout(MainActivity.this);
            who.setGravity(Gravity.CENTER_VERTICAL);
            who.setPadding(dp(12), dp(12), dp(12), dp(4));
            avatar = new ImageView(MainActivity.this);
            avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
            avatar.setBackgroundColor(Color.DKGRAY);
            who.addView(avatar, new LinearLayout.LayoutParams(dp(72), dp(72)));
            tName = new TextView(MainActivity.this);
            tName.setText(nameHint);
            tName.setTextColor(Color.WHITE);
            tName.setTextSize(20);
            tName.setMaxLines(2);
            tName.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tName.setPadding(dp(12), 0, 0, 0);
            tName.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
            tName.setTextAlignment(View.TEXT_ALIGNMENT_TEXT_START);
            who.addView(tName, new LinearLayout.LayoutParams(0, -2, 1f));
            head.addView(who);
            tSubs = new TextView(MainActivity.this);
            tSubs.setTextColor(Color.LTGRAY);
            tSubs.setPadding(dp(12), dp(2), dp(12), dp(2));
            tSubs.setVisibility(View.GONE);
            head.addView(tSubs);
            tDesc = new TextView(MainActivity.this);
            tDesc.setTextColor(Color.LTGRAY);
            tDesc.setTextSize(13);
            tDesc.setMaxLines(3);
            tDesc.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tDesc.setPadding(dp(12), dp(4), dp(12), dp(4));
            tDesc.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
            tDesc.setTextAlignment(View.TEXT_ALIGNMENT_TEXT_START);
            tDesc.setVisibility(View.GONE);
            tDesc.setOnClickListener(v -> tDesc.setMaxLines(tDesc.getMaxLines() == 3 ? 40 : 3));
            head.addView(tDesc);
            bSub = new Button(MainActivity.this);
            bSub.setText("Subscribe");
            bSub.setEnabled(false);
            bSub.setOnClickListener(v -> toggleSub());
            head.addView(bSub, new LinearLayout.LayoutParams(-1, -2));
            TextView note = new TextView(MainActivity.this);
            note.setText("Local follow saved in this app, not a YouTube subscription. / \u0645\u062A\u0627\u0628\u0639\u0629 \u0645\u062D\u0644\u064A\u0629 \u062F\u0627\u062E\u0644 \u0627\u0644\u062A\u0637\u0628\u064A\u0642 (\u0644\u064A\u0633\u062A \u0627\u0634\u062A\u0631\u0627\u0643\u064B\u0627 \u0641\u064A \u064A\u0648\u062A\u064A\u0648\u0628).");
            note.setTextColor(Color.GRAY);
            note.setTextSize(11);
            note.setPadding(dp(12), dp(2), dp(12), dp(8));
            head.addView(note);
            tStatus = new TextView(MainActivity.this);
            tStatus.setTextColor(Color.LTGRAY);
            tStatus.setPadding(dp(12), dp(8), dp(12), dp(8));
            head.addView(tStatus);
            bRetry = new Button(MainActivity.this);
            bRetry.setText("Retry / \u0625\u0639\u0627\u062F\u0629 \u0627\u0644\u0645\u062D\u0627\u0648\u0644\u0629");
            bRetry.setVisibility(View.GONE);
            bRetry.setOnClickListener(v -> load());
            head.addView(bRetry, new LinearLayout.LayoutParams(-1, -2));
            lv.addHeaderView(head, null, false);
            ad = new ResultAdapter(vl);
            lv.setAdapter(ad);
            lv.setOnItemClickListener((p, v, pos, id) -> {
                int i = pos - lv.getHeaderViewsCount();
                if (i < 0 || i >= vl.size()) return;
                queue = new ArrayList<>(vl);
                queuePos = i;
                Vid pick = vl.get(i);
                dlg.dismiss();
                play(pick.url, pick.name);
            });
            lv.setOnScrollListener(new android.widget.AbsListView.OnScrollListener() {
                @Override
                public void onScrollStateChanged(android.widget.AbsListView v, int st) {
                }

                @Override
                public void onScroll(android.widget.AbsListView v, int first, int visible, int total) {
                    if (next != null && !busy && total > 0 && first + visible >= total - 3) more();
                }
            });
            rt.addView(lv, new LinearLayout.LayoutParams(-1, 0, 1f));
            dlg.setContentView(rt);
            dlg.setOnDismissListener(d -> {
                if (profileDlg == dlg) profileDlg = null;
            });
            profileDlg = dlg;
            dlg.show();
            load();
        }

        void refreshSub() {
            bSub.setText(ci != null && isSubscribed(ci.getUrl()) ? "Unsubscribe" : "Subscribe");
        }

        void toggleSub() {
            if (ci == null) return;
            String u = ci.getUrl();
            if (isSubscribed(u)) {
                removeSubUrl(u);
            } else {
                subs.add(new String[]{u, ci.getName()});
                saveSubs();
                if (mode == 2) showSubs();
            }
            refreshSub();
        }

        void load() {
            tStatus.setVisibility(View.VISIBLE);
            tStatus.setText("Loading channel...");
            bRetry.setVisibility(View.GONE);
            io.execute(() -> {
                try {
                    final ChannelInfo c = ChannelInfo.getInfo(ServiceList.YouTube, url);
                    org.schabi.newpipe.extractor.linkhandler.ListLinkHandler pick = null;
                    for (org.schabi.newpipe.extractor.linkhandler.ListLinkHandler h : c.getTabs()) {
                        if (h.getContentFilters().contains("videos")) {
                            pick = h;
                            break;
                        }
                    }
                    if (pick == null && !c.getTabs().isEmpty()) pick = c.getTabs().get(0);
                    final List<Vid> first = new ArrayList<>();
                    org.schabi.newpipe.extractor.Page np = null;
                    if (pick != null) {
                        ChannelTabInfo ti = ChannelTabInfo.getInfo(ServiceList.YouTube, pick);
                        for (InfoItem it : ti.getRelatedItems()) {
                            if (it instanceof StreamInfoItem) first.add(Vid.of((StreamInfoItem) it));
                        }
                        np = ti.getNextPage();
                    }
                    final org.schabi.newpipe.extractor.linkhandler.ListLinkHandler ptab = pick;
                    final org.schabi.newpipe.extractor.Page pnp = np;
                    runOnUiThread(() -> {
                        if (!dlg.isShowing()) return;
                        ci = c;
                        tab = ptab;
                        next = pnp;
                        tName.setText(c.getName());
                        if (c.getSubscriberCount() >= 0) {
                            tSubs.setText(String.format(Locale.getDefault(), "%,d subscribers", c.getSubscriberCount()));
                            tSubs.setVisibility(View.VISIBLE);
                        }
                        String d = c.getDescription();
                        if (d != null && !d.trim().isEmpty()) {
                            tDesc.setText(d.trim());
                            tDesc.setVisibility(View.VISIBLE);
                        }
                        if (!c.getAvatars().isEmpty()) loadInto(avatar, c.getAvatars().get(0).getUrl());
                        if (!c.getBanners().isEmpty()) loadInto(banner, c.getBanners().get(0).getUrl());
                        bSub.setEnabled(true);
                        refreshSub();
                        vl.clear();
                        vl.addAll(Vid.dedupe(first));
                        ad.notifyDataSetChanged();
                        if (vl.isEmpty()) {
                            tStatus.setText("No videos available for this channel.");
                        } else {
                            tStatus.setVisibility(View.GONE);
                        }
                    });
                } catch (Throwable e) {
                    android.util.Log.w("Mawj", "channel profile failed: " + e);
                    runOnUiThread(() -> {
                        if (!dlg.isShowing()) return;
                        tStatus.setText("Could not load this channel (" + (online() ? "YouTube or network error" : "no internet connection") + "). Press Retry.");
                        bRetry.setVisibility(View.VISIBLE);
                    });
                }
            });
        }

        void more() {
            if (next == null || tab == null) return;
            busy = true;
            final org.schabi.newpipe.extractor.Page np = next;
            io.execute(() -> {
                try {
                    org.schabi.newpipe.extractor.ListExtractor.InfoItemsPage<InfoItem> pg =
                            ChannelTabInfo.getMoreItems(ServiceList.YouTube, tab, np);
                    final List<Vid> add = new ArrayList<>();
                    for (InfoItem it : pg.getItems()) {
                        if (it instanceof StreamInfoItem) add.add(Vid.of((StreamInfoItem) it));
                    }
                    final org.schabi.newpipe.extractor.Page nn = pg.getNextPage();
                    runOnUiThread(() -> {
                        if (!dlg.isShowing()) return;
                        List<Vid> all = new ArrayList<>(vl);
                        all.addAll(add);
                        vl.clear();
                        vl.addAll(Vid.dedupe(all));
                        next = nn;
                        busy = false;
                        ad.notifyDataSetChanged();
                    });
                } catch (Throwable e) {
                    android.util.Log.w("Mawj", "channel page failed: " + e);
                    runOnUiThread(() -> {
                        next = null;
                        busy = false;
                    });
                }
            });
        }
    }

    private LinearLayout feedBar;
''')

open(p, "w", encoding="utf-8").write(s)
print("PROFILE OK")
