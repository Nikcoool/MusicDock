// Only inspect visible page controls. Never read log-in forms, storage or cookies.
// Return 1 for an account control, -1 for a sign-in prompt, 0 if inconclusive.
(function (platform, openLogin) {
  if (location.protocol !== "https:" || location.port) return 0
  const visible = e => {
    const style = getComputedStyle(e)
    return e.getClientRects().length && style.visibility === "visible" && style.opacity !== "0"
  }
  const find = css => Array.from(document.querySelectorAll(css)).find(visible)
  const mobileHosts = {
    netease: ["y.music.163.com", "m.music.163.com"],
    qq: ["m.y.qq.com", "i2.y.qq.com", "i.y.qq.com"],
    kuwo: ["m.kuwo.cn"],
    kugou: ["m.kugou.com"],
    "5sing": []
  }
  if (platform === "kugou" && location.hostname === "login-user.kugou.com") {
    const phone = document.querySelector("#KgPopupPhone")
    const sw = document.querySelector(".kg_popup_switch")
    if (phone && sw && !phone.getClientRects().length) sw.click()
    return -1
  }
  if (platform === "netease" && location.pathname.indexOf("/m/login") >= 0) {
    const btn = Array.from(document.querySelectorAll("button,a,div,span"))
      .filter(visible)
      .find(e => (e.textContent || "").trim() === "手机号登录")
    if (btn && !window.__musicdockNeteasePhone) { window.__musicdockNeteasePhone = true; btn.click() }
    return -1
  }
  const mobile = (mobileHosts[platform] || []).includes(location.hostname)
  if (mobile) {
    const textOf = e => (e.textContent || "").replace(/\s+/g, "")
    const loginText = /^(登录|立即登录|登录\/注册|登入|请登录)$/
    const candidates = Array.from(document.querySelectorAll("a,button,span,div,p,[role='button']"))
      .filter(visible)
      .filter(e => loginText.test(textOf(e)))
      .filter(e => !Array.from(e.children).some(c => loginText.test(textOf(c))))
    const signIn = candidates[0]
    if (signIn) {
      if (openLogin) signIn.click()
      return -1
    }
    const accountText = /^(退出登录|退出|切换账号|我的账号|账号管理)$/
    const account = Array.from(document.querySelectorAll("a,button,span,div,p"))
      .filter(visible)
      .find(e => accountText.test(textOf(e)))
    if (account) return 1
    return 0
  }
  const rules = {
    netease: ["music.163.com", ".m-tophead .head img,.m-tophead a[href*='/user/home'] img", ".m-tophead a.link"],
    qq: ["y.qq.com", ".mod_top_login .top_login__cover,.mod_top_login .top_login__user img", ".mod_top_login a.top_login__link"],
    kuwo: ["www.kuwo.cn", ".nav_r .user_img_out img,.nav_r .user_icon img", ".nav_r .reg_text span"],
    kugou: ["www.kugou.com", ".cmhead1_d5._login + div img,._user img,.cmhead1_d6 img", ".cmhead1_d5._login"],
    "5sing": ["5sing.kugou.com", ".top_user a[href*='logout'],.top_user img,.top_bar a[href*='logout']", "a.top_login_btn,a[href='https://5sing.kugou.com/login']"]
  }
  const rule = rules[platform]
  if (!rule || (location.hostname !== rule[0] && !location.hostname.endsWith("." + rule[0]))) return 0
  const signIn = find(rule[2])
  if (signIn) {
    if (openLogin && /登录|登入/.test(signIn.textContent.trim()) && !window.__musicdockLoginClicked) {
      window.__musicdockLoginClicked = true
      signIn.click()
    }
    return -1
  }
  return find(rule[1]) ? 1 : 0
})
