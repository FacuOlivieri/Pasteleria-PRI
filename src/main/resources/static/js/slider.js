/* =========================================================================
   slider.js - the product image carousel, shared by the catalog cards and
   the product detail page.

   Nothing here cancels a click. On a catalog card the media box is a link to
   the detail page, and a <button> nested inside an <a> navigates no matter
   what the button's own handler does - so the templates render the arrows as
   siblings of that link instead. The markup keeps them apart, not the JS.

   Products with fewer than two images render no arrows and no dots at all,
   which is why every slider reached below is safe to wire up.
   ========================================================================= */

(function () {
    'use strict';

    var ACTIVE_CLASS = 'is-active';

    document.addEventListener('DOMContentLoaded', function () {
        var sliders = document.querySelectorAll('[data-slider]');

        Array.prototype.forEach.call(sliders, function (slider) {
            setUpSlider(slider);
        });
    });

    // Each call keeps its own index in this closure, so the twelve sliders on
    // the catalog page never share a position.
    function setUpSlider(slider) {
        var track = slider.querySelector('[data-slider-track]');
        if (!track) {
            return;
        }

        var slides = track.querySelectorAll('.slider__slide');
        if (slides.length < 2) {
            return;
        }

        var dots = slider.querySelectorAll('[data-slider-dot]');
        var prevBtn = slider.querySelector('[data-slider-prev]');
        var nextBtn = slider.querySelector('[data-slider-next]');
        var index = 0;

        function goTo(target) {
            // Two modulos: the first wraps past the end, the second turns the
            // negative result of stepping back from slide 0 into the last one.
            index = ((target % slides.length) + slides.length) % slides.length;
            track.style.transform = 'translateX(' + (index * -100) + '%)';
            markActiveDot(dots, index);
        }

        if (prevBtn) {
            prevBtn.addEventListener('click', function () {
                goTo(index - 1);
            });
        }

        if (nextBtn) {
            nextBtn.addEventListener('click', function () {
                goTo(index + 1);
            });
        }

        Array.prototype.forEach.call(dots, function (dot, position) {
            dot.addEventListener('click', function () {
                goTo(position);
            });
        });

        markActiveDot(dots, index);
    }

    function markActiveDot(dots, index) {
        Array.prototype.forEach.call(dots, function (dot, position) {
            if (position === index) {
                dot.classList.add(ACTIVE_CLASS);
                dot.setAttribute('aria-current', 'true');
                return;
            }
            dot.classList.remove(ACTIVE_CLASS);
            dot.removeAttribute('aria-current');
        });
    }
})();
