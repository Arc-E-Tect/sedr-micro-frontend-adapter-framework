package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.login;

/**
 * A login asks for a page that isn't on the allow-list.
 */
class PageNotAllowedException extends RuntimeException {

    PageNotAllowedException() {
        super("The redirect_uri is not allowed");
    }
}
